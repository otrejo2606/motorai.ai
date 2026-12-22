package ai.motoria.bluebook.service;

import ai.motoria.bluebook.domain.BluebookMath;
import ai.motoria.bluebook.domain.GroupFigures;
import ai.motoria.bluebook.domain.MarketSnapshot;
import ai.motoria.bluebook.domain.SampleLevel;
import ai.motoria.bluebook.dto.BluebookViews;
import ai.motoria.bluebook.exception.BluebookErrorCodes;
import ai.motoria.bluebook.repository.MarketSnapshotRepository;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.CurrencyConversionPort;
import ai.motoria.common.port.ListingBluebookPort;
import ai.motoria.common.port.ListingBluebookPort.Observation;
import ai.motoria.common.port.ReferencePricePort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Public answers of the price guide (add-bluebook, design D4). The figures are computed with the listings published
 * right now, in colones (dollars converted with the rate in force); the trend comes from the daily snapshots. Below
 * the minimum sample NO figure is given: the answer says INSUFFICIENT_DATA and what is known (how many listings there
 * are, which years have them, the reference prices loaded with their source). Nothing here identifies a listing.
 */
@ApplicationScoped
public class BluebookService {

    static final int MIN_YEAR = 1950;
    static final int MAX_SERIES = 60;
    static final int MAX_MODELS = 500;

    @Inject
    ListingBluebookPort listings;

    @Inject
    ReferencePricePort referencePrices;

    @Inject
    CurrencyConversionPort currencyConversionPort;

    @Inject
    MarketSnapshotRepository repository;

    @Inject
    BluebookSettings settings;

    /**
     * @param year null = every year of the model
     * @throws InvalidRequestException BLUEBOOK_QUERY_INVALID
     */
    @Transactional
    public BluebookViews.Guide guide(String make, String model, Integer year) {
        BluebookKeys keys = BluebookKeys.of(make, model);
        LocalDate today = settings.today();
        if (year != null && (year < MIN_YEAR || year > today.getYear() + 1)) {
            throw new InvalidRequestException(BluebookErrorCodes.BLUEBOOK_QUERY_INVALID, "The year is out of range");
        }
        int minSample = settings.minSample();
        List<Observation> ofModel = listings.published(settings.country(), keys.makeKey(), keys.modelKey());
        String category = dominantCategory(ofModel);
        List<Observation> sameCategory = ofModel.stream()
                .filter(observation -> Objects.equals(category, observation.category())).toList();
        List<Observation> group = year == null ? sameCategory : sameCategory.stream()
                .filter(observation -> year.equals(observation.modelYear())).toList();

        String brand = BluebookSnapshotService.mostFrequent(sameCategory.stream().map(Observation::brand).toList());
        String modelName = BluebookSnapshotService.mostFrequent(sameCategory.stream().map(Observation::model).toList());
        GroupFigures figures = GroupFigures.of(group, currencyConversionPort::toColones, settings.outlierFactor(),
                minSample);
        boolean enough = figures.pricedCount() >= minSample;

        List<BluebookViews.ReferenceSource> references = year == null ? List.of()
                : references(keys, brand, modelName, year, today);
        String status = enough ? BluebookViews.STATUS_OK
                : references.isEmpty() ? BluebookViews.STATUS_INSUFFICIENT : BluebookViews.STATUS_REFERENCE_ONLY;
        String source = enough ? BluebookViews.SOURCE_LISTINGS
                : references.isEmpty() ? null : BluebookViews.SOURCE_REFERENCES;

        BluebookViews.Figures publicFigures = null;
        BluebookViews.Mileage mileage = null;
        BluebookViews.Trend trend = null;
        BluebookViews.Sales sales = null;
        String level = null;
        if (enough) {
            publicFigures = new BluebookViews.Figures(round(figures.average()), round(figures.median()),
                    round(figures.p10()), round(figures.p90()), figures.pricedCount(), figures.excluded(),
                    figures.usdCount(), figures.usdCount() > 0 ? currencyConversionPort.colonesPerDollar() : null);
            mileage = figures.mileageMedian() == null ? null : new BluebookViews.Mileage(
                    roundKm(figures.mileageMedian()), roundKm(figures.mileageLow()), roundKm(figures.mileageHigh()));
            level = SampleLevel.of(figures.pricedCount(), settings.mediumSample(), settings.highSample()).name();
            List<MarketSnapshot> history = category == null ? List.of() : repository.series(settings.country(),
                    keys.makeKey(), keys.modelKey(), year == null ? MarketSnapshot.ALL_YEARS : year, category,
                    today.minusDays(settings.trendDays()), today);
            trend = trend(history, figures, today);
            sales = sales(history, today);
        }
        return new BluebookViews.Guide(status, keys.makeKey(), keys.modelKey(), brand, modelName, year, category,
                GroupFigures.CRC, today, group.size(), minSample, level, source, publicFigures, mileage, trend, sales,
                references, years(sameCategory, minSample),
                points(sameCategory, year, brand, modelName, enough, minSample));
    }

    /** Models with enough sample in the last snapshot, biggest first. */
    @Transactional
    public List<BluebookViews.ModelEntry> models(int limit) {
        int minSample = settings.minSample();
        List<BluebookViews.ModelEntry> entries = new ArrayList<>();
        for (ModelGroup group : modelGroups()) {
            MarketSnapshot all = group.all();
            if (all == null || all.pricedCount() < minSample) {
                continue;
            }
            entries.add(new BluebookViews.ModelEntry(all.makeKey(), all.modelKey(), all.brand(), all.model(),
                    all.category(), SampleLevel.of(all.pricedCount(), settings.mediumSample(), settings.highSample())
                    .name(), group.years().stream().filter(row -> row.pricedCount() >= minSample)
                    .map(MarketSnapshot::modelYear).sorted(Comparator.reverseOrder()).toList()));
            if (entries.size() >= Math.max(1, Math.min(limit, MAX_MODELS))) {
                break;
            }
        }
        return entries;
    }

    /**
     * Rows of the last snapshot grouped by model: one group per make and model with its dominant category (the one
     * with more listings), biggest first.
     */
    List<ModelGroup> modelGroups() {
        Optional<LocalDate> day = repository.latestDay(settings.country());
        if (day.isEmpty()) {
            return List.of();
        }
        Map<String, Map<String, List<MarketSnapshot>>> byModel = new LinkedHashMap<>();
        for (MarketSnapshot row : repository.ofDay(settings.country(), day.get())) {
            byModel.computeIfAbsent(row.modelKey(), ignored -> new LinkedHashMap<>())
                    .computeIfAbsent(row.category(), ignored -> new ArrayList<>()).add(row);
        }
        List<ModelGroup> groups = new ArrayList<>();
        for (Map<String, List<MarketSnapshot>> categories : byModel.values()) {
            ModelGroup best = null;
            for (List<MarketSnapshot> rows : categories.values()) {
                MarketSnapshot all = rows.stream().filter(row -> row.modelYear() == MarketSnapshot.ALL_YEARS)
                        .findFirst().orElse(null);
                List<MarketSnapshot> years = rows.stream().filter(row -> row.modelYear() != MarketSnapshot.ALL_YEARS)
                        .sorted(Comparator.comparingInt(MarketSnapshot::modelYear).reversed()).toList();
                ModelGroup candidate = new ModelGroup(day.get(), all, years);
                if (best == null || candidate.listings() > best.listings()) {
                    best = candidate;
                }
            }
            if (best != null && best.all() != null) {
                groups.add(best);
            }
        }
        groups.sort(Comparator.comparingInt(ModelGroup::listings).reversed()
                .thenComparing(group -> group.all().modelKey()));
        return groups;
    }

    record ModelGroup(LocalDate day, MarketSnapshot all, List<MarketSnapshot> years) {
        int listings() {
            return all == null ? 0 : all.activeCount();
        }
    }

    // ---------- Pieces of the guide ----------

    private List<BluebookViews.ReferenceSource> references(BluebookKeys keys, String brand, String modelName, int year,
                                                           LocalDate today) {
        List<ReferencePricePort.Reference> found = referencePrices.inForce(settings.country(), keys.modelKey(),
                brand != null ? brand : BluebookKeys.words(keys.makeKey()),
                modelName != null ? modelName : BluebookKeys.words(keys.modelPart()), year, today);
        Map<String, List<ReferencePricePort.Reference>> bySource = new TreeMap<>();
        for (ReferencePricePort.Reference reference : found) {
            if (reference.sourceName() != null && !reference.sourceName().isBlank()) {
                bySource.computeIfAbsent(reference.sourceName().trim(), ignored -> new ArrayList<>()).add(reference);
            }
        }
        List<BluebookViews.ReferenceSource> sources = new ArrayList<>();
        bySource.forEach((name, list) -> {
            List<BigDecimal> prices = BluebookMath.sorted(list.stream()
                    .map(reference -> GroupFigures.colones(reference.price(), reference.currency(),
                            currencyConversionPort::toColones))
                    .filter(Objects::nonNull).toList());
            if (prices.isEmpty()) {
                return;
            }
            LocalDate date = list.stream().map(ReferencePricePort.Reference::sourceDate).filter(Objects::nonNull)
                    .max(Comparator.naturalOrder()).orElse(null);
            sources.add(new BluebookViews.ReferenceSource(name, date, prices.size(),
                    round(BluebookMath.average(prices)), round(prices.get(0)), round(prices.get(prices.size() - 1))));
        });
        return sources;
    }

    /** History with enough sample, thinned to at most {@link #MAX_SERIES} points, and today's figure at the end. */
    BluebookViews.Trend trend(List<MarketSnapshot> history, GroupFigures current, LocalDate today) {
        int minSample = settings.minSample();
        List<MarketSnapshot> usable = history.stream()
                .filter(row -> row.priceMedian() != null && row.pricedCount() >= minSample
                        && row.snapshotDate().isBefore(today))
                .sorted(Comparator.comparing(MarketSnapshot::snapshotDate)).toList();
        List<BluebookViews.TrendPoint> series = new ArrayList<>();
        int step = (int) Math.ceil(usable.size() / (double) MAX_SERIES);
        for (int index = 0; index < usable.size(); index++) {
            // Counting from the end keeps the most recent snapshot whatever the step.
            if (step <= 1 || (usable.size() - 1 - index) % step == 0) {
                MarketSnapshot row = usable.get(index);
                series.add(new BluebookViews.TrendPoint(row.snapshotDate(), round(row.priceMedian()),
                        row.pricedCount()));
            }
        }
        series.add(new BluebookViews.TrendPoint(today, round(current.median()), current.pricedCount()));
        return new BluebookViews.Trend(series, change(usable, current.median(), today.minusDays(30)),
                change(usable, current.median(), today.minusDays(90)),
                usable.isEmpty() ? today : usable.get(0).snapshotDate(),
                usable.stream().anyMatch(MarketSnapshot::demo));
    }

    /** Against the last snapshot on or before {@code target}, when it is at most the tolerance older. */
    private BigDecimal change(List<MarketSnapshot> usable, BigDecimal current, LocalDate target) {
        LocalDate oldest = target.minusDays(settings.trendToleranceDays());
        return usable.stream()
                .filter(row -> !row.snapshotDate().isAfter(target) && !row.snapshotDate().isBefore(oldest))
                .max(Comparator.comparing(MarketSnapshot::snapshotDate))
                .map(row -> BluebookMath.changePercent(current, row.priceMedian())).orElse(null);
    }

    /** Sold figures of the most recent snapshot of the last week, only with enough sold listings. */
    private BluebookViews.Sales sales(List<MarketSnapshot> history, LocalDate today) {
        return history.stream().filter(row -> !row.snapshotDate().isBefore(today.minusDays(7)))
                .max(Comparator.comparing(MarketSnapshot::snapshotDate))
                .filter(row -> row.soldCount() >= settings.minSoldSample())
                .map(row -> new BluebookViews.Sales(row.periodDays(), row.soldCount(),
                        round(row.closingPriceMedian()), row.daysListedMedian(), row.snapshotDate()))
                .orElse(null);
    }

    private static List<BluebookViews.YearCount> years(List<Observation> observations, int minSample) {
        Map<Integer, Long> counts = observations.stream().filter(observation -> observation.modelYear() != null)
                .collect(Collectors.groupingBy(Observation::modelYear, Collectors.counting()));
        return counts.entrySet().stream().sorted(Map.Entry.<Integer, Long>comparingByKey().reversed())
                .map(entry -> new BluebookViews.YearCount(entry.getKey(), entry.getValue().intValue(),
                        entry.getValue() >= minSample))
                .toList();
    }

    /**
     * Anonymous points of the scatter charts: the listings of the year asked for and the years around it (or of every
     * year). Rounded price and mileage, sorted by price so their order says nothing; none without figures.
     */
    private BluebookViews.Points points(List<Observation> observations, Integer year, String brand, String modelName,
                                        boolean enough, int minSample) {
        Integer from = year == null ? null : year - settings.yearWindow();
        Integer to = year == null ? null : year + settings.yearWindow();
        List<BluebookViews.Point> points = new ArrayList<>();
        if (enough) {
            for (Observation observation : observations) {
                Integer modelYear = observation.modelYear();
                if (year != null && (modelYear == null || modelYear < from || modelYear > to)) {
                    continue;
                }
                BigDecimal colones = GroupFigures.colones(observation.price(), observation.currency(),
                        currencyConversionPort::toColones);
                if (colones != null) {
                    points.add(new BluebookViews.Point(round(colones), modelYear,
                            observation.mileage() == null || observation.mileage() <= 0 ? null
                                    : roundKm(observation.mileage()),
                            !GroupFigures.CRC.equals(observation.currency())));
                }
            }
            points = dropOutliers(points);
            points.sort(Comparator.comparing(BluebookViews.Point::price));
            points = thin(points, settings.maxPoints());
        }
        int converted = (int) points.stream().filter(BluebookViews.Point::converted).count();
        return new BluebookViews.Points(enough ? BluebookViews.STATUS_OK : BluebookViews.STATUS_INSUFFICIENT,
                GroupFigures.CRC, brand, modelName, from, to, points.size(), minSample, converted,
                converted > 0 ? currencyConversionPort.colonesPerDollar() : null, null, List.copyOf(points));
    }

    private List<BluebookViews.Point> dropOutliers(List<BluebookViews.Point> points) {
        List<BigDecimal> kept = BluebookMath.withoutOutliers(
                BluebookMath.sorted(points.stream().map(BluebookViews.Point::price).toList()),
                settings.outlierFactor(), settings.minSample());
        if (kept.isEmpty() || kept.size() == points.size()) {
            return points;
        }
        BigDecimal low = kept.get(0);
        BigDecimal high = kept.get(kept.size() - 1);
        return points.stream().filter(point -> point.price().compareTo(low) >= 0 && point.price().compareTo(high) <= 0)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private static <T> List<T> thin(List<T> sorted, int max) {
        if (sorted.size() <= max) {
            return sorted;
        }
        List<T> thinned = new ArrayList<>(max);
        for (int index = 0; index < max; index++) {
            thinned.add(sorted.get((int) ((long) index * (sorted.size() - 1) / (max - 1))));
        }
        return thinned;
    }

    /** The category with more listings; ties go to the first in alphabetical order. Null without listings. */
    static String dominantCategory(List<Observation> observations) {
        return observations.stream().map(Observation::category).filter(Objects::nonNull)
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting())).entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .map(Map.Entry::getKey).findFirst().orElse(null);
    }

    private BigDecimal round(BigDecimal value) {
        return BluebookMath.round(value, settings.roundTo());
    }

    private static Integer roundKm(Integer km) {
        return km == null ? null : Math.round(km / 1000f) * 1000;
    }
}
