package ai.motoria.bluebook.service;

import ai.motoria.bluebook.domain.BluebookMath;
import ai.motoria.bluebook.domain.GroupFigures;
import ai.motoria.bluebook.domain.MarketSnapshot;
import ai.motoria.bluebook.repository.MarketSnapshotRepository;
import ai.motoria.common.port.CurrencyConversionPort;
import ai.motoria.common.port.ListingBluebookPort;
import ai.motoria.common.port.ListingBluebookPort.Observation;
import ai.motoria.common.port.ListingBluebookPort.Sale;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Daily snapshot of the market (add-bluebook, design D2): one row per make, model, year and category, plus one row per
 * make, model and category for every year together. It also keeps the price trajectory of each listing. Idempotent:
 * a day that already has its run is skipped (unless forced, and then its rows are replaced, never duplicated). A day
 * that was missed cannot be rebuilt later (yesterday's listings are not today's): the catch-up takes today's snapshot
 * as soon as the service is back, and the trend tolerates the gap.
 */
@ApplicationScoped
public class BluebookSnapshotService {

    public static final String TRIGGER_SCHEDULE = "SCHEDULE";
    public static final String TRIGGER_CATCH_UP = "CATCH_UP";
    public static final String TRIGGER_MANUAL = "MANUAL";

    static final int LABEL_MAX = 120;

    @Inject
    ListingBluebookPort listings;

    @Inject
    CurrencyConversionPort currencyConversionPort;

    @Inject
    MarketSnapshotRepository repository;

    @Inject
    BluebookSettings settings;

    /**
     * @param taken  false when the day already had its snapshot and nothing was done
     * @param groups rows written (year groups plus model groups)
     */
    public record Outcome(boolean taken, LocalDate day, int groups, int listings, int sold, int priceChanges) {
    }

    @Transactional
    public Outcome take(LocalDate day, String trigger, boolean force) {
        String country = settings.country();
        repository.lock(country, day);
        if (!force && repository.runExists(country, day)) {
            return new Outcome(false, day, 0, 0, 0, 0);
        }
        int priceChanges = listings.recordPriceTrajectory(country, day);
        List<Observation> observations = listings.published(country, null, null);
        Instant soldTo = day.plusDays(1).atStartOfDay(settings.zone()).toInstant();
        Instant soldFrom = day.plusDays(1L - settings.soldPeriodDays()).atStartOfDay(settings.zone()).toInstant();
        List<Sale> sales = listings.soldBetween(country, soldFrom, soldTo);

        List<MarketSnapshot> snapshots = build(country, day, observations, sales);
        repository.deleteDay(country, day);
        snapshots.forEach(repository::insert);
        BigDecimal rate = snapshots.stream().map(MarketSnapshot::fxRate).filter(java.util.Objects::nonNull).findFirst()
                .orElse(null);
        repository.saveRun(country, day, trigger, snapshots.size(), observations.size(), sales.size(), priceChanges,
                rate);
        Log.infov("bluebook.snapshot day={0} trigger={1} groups={2} listings={3} sold={4} priceChanges={5}", day,
                trigger, snapshots.size(), observations.size(), sales.size(), priceChanges);
        return new Outcome(true, day, snapshots.size(), observations.size(), sales.size(), priceChanges);
    }

    /** Pure: the rows of a day from the observations and the sales of the period. */
    List<MarketSnapshot> build(String country, LocalDate day, List<Observation> observations, List<Sale> sales) {
        Map<GroupKey, List<Observation>> active = new LinkedHashMap<>();
        for (Observation observation : observations) {
            if (!usable(observation.makeKey(), observation.modelKey(), observation.category())) {
                continue;
            }
            for (GroupKey key : keys(observation.makeKey(), observation.modelKey(), observation.modelYear(),
                    observation.category())) {
                active.computeIfAbsent(key, ignored -> new ArrayList<>()).add(observation);
            }
        }
        Map<GroupKey, List<Sale>> sold = new LinkedHashMap<>();
        for (Sale sale : sales) {
            if (!usable(sale.makeKey(), sale.modelKey(), sale.category())) {
                continue;
            }
            for (GroupKey key : keys(sale.makeKey(), sale.modelKey(), sale.modelYear(), sale.category())) {
                sold.computeIfAbsent(key, ignored -> new ArrayList<>()).add(sale);
            }
        }
        List<GroupKey> all = new ArrayList<>(active.keySet());
        sold.keySet().stream().filter(key -> !active.containsKey(key)).forEach(all::add);

        BigDecimal[] rate = new BigDecimal[1];
        List<MarketSnapshot> snapshots = new ArrayList<>(all.size());
        for (GroupKey key : all) {
            List<Observation> group = active.getOrDefault(key, List.of());
            List<Sale> groupSales = sold.getOrDefault(key, List.of());
            GroupFigures figures = GroupFigures.of(group, currencyConversionPort::toColones, settings.outlierFactor(),
                    settings.minSample());
            List<BigDecimal> closing = BluebookMath.sorted(groupSales.stream()
                    .map(sale -> GroupFigures.colones(sale.price(), sale.currency(), currencyConversionPort::toColones))
                    .filter(java.util.Objects::nonNull).toList());
            boolean converted = figures.usdCount() > 0
                    || groupSales.stream().anyMatch(sale -> !GroupFigures.CRC.equals(sale.currency()));
            if (converted && rate[0] == null) {
                rate[0] = currencyConversionPort.colonesPerDollar();
            }
            List<Integer> days = groupSales.stream().map(Sale::daysListed)
                    .filter(value -> value != null && value >= 0).toList();
            snapshots.add(new MarketSnapshot(country, day, key.makeKey(), key.modelKey(),
                    label(mostFrequent(group, groupSales, Observation::brand, Sale::brand), key.makeKey()),
                    label(mostFrequent(group, groupSales, Observation::model, Sale::model), key.modelKey()),
                    key.modelYear(), key.category(), figures.activeCount(), figures.pricedCount(), figures.median(),
                    figures.average(), figures.p10(), figures.p90(), figures.mileageMedian(), figures.usdCount(),
                    converted ? rate[0] : null, settings.soldPeriodDays(), groupSales.size(),
                    BluebookMath.median(closing), BluebookMath.medianInt(days), false));
        }
        snapshots.sort(Comparator.comparing(MarketSnapshot::makeKey).thenComparing(MarketSnapshot::modelKey)
                .thenComparing(MarketSnapshot::category).thenComparingInt(MarketSnapshot::modelYear));
        return snapshots;
    }

    private static boolean usable(String makeKey, String modelKey, String category) {
        return makeKey != null && !makeKey.isBlank() && makeKey.length() <= LABEL_MAX && modelKey != null
                && !modelKey.isBlank() && modelKey.length() <= 250 && category != null;
    }

    /** The year group (when the year is known and plausible) and the group of every year. */
    private static List<GroupKey> keys(String makeKey, String modelKey, Integer year, String category) {
        GroupKey model = new GroupKey(makeKey, modelKey, MarketSnapshot.ALL_YEARS, category);
        if (year == null || year < 1900 || year > 2200) {
            return List.of(model);
        }
        return List.of(new GroupKey(makeKey, modelKey, year, category), model);
    }

    private static String mostFrequent(List<Observation> group, List<Sale> sales,
                                       Function<Observation, String> ofObservation, Function<Sale, String> ofSale) {
        List<String> values = group.isEmpty() ? sales.stream().map(ofSale).toList()
                : group.stream().map(ofObservation).toList();
        return mostFrequent(values);
    }

    /** Most frequent spelling; ties go to the first in alphabetical order so that the answer is stable. */
    static String mostFrequent(List<String> values) {
        return values.stream().filter(value -> value != null && !value.isBlank())
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .map(Map.Entry::getKey).findFirst().orElse(null);
    }

    private static String label(String value, String fallback) {
        String label = value == null || value.isBlank() ? fallback : value.trim();
        return label.length() <= LABEL_MAX ? label : label.substring(0, LABEL_MAX);
    }

    record GroupKey(String makeKey, String modelKey, int modelYear, String category) {
    }
}
