package ai.motoria.vehicle.service;

import ai.motoria.common.port.CurrencyConversionPort;
import ai.motoria.common.port.FiscalDeviation;
import ai.motoria.common.port.MarketPriceSample;
import ai.motoria.common.port.MarketPriceSamplePort;
import ai.motoria.common.port.MarketPriceSource;
import ai.motoria.vehicle.domain.FiscalStatistics;
import ai.motoria.vehicle.dto.FiscalStatsViews;
import ai.motoria.vehicle.dto.FiscalStatsViews.GroupBy;
import ai.motoria.vehicle.repository.VehicleFiscalValueRepository;
import ai.motoria.vehicle.repository.VehicleFiscalValueRepository.LatestFiscalValue;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.math.MathContext;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Deviation between the market value and the fiscal value (add-valor-fiscal-estadisticas, D3–D5). Each vehicle with a
 * fiscal value is paired with one market value of the chosen source, in colones (USD at the rate in force):
 * <ul>
 *   <li>LISTING: price of its most recent PUBLISHED or SOLD listing;</li>
 *   <li>CLOSING: most recent closing (final price of an assisted sale, or price agreed in a notarial file);</li>
 *   <li>REFERENCE: median of the reference prices in force for its brand, model and year.</li>
 * </ul>
 * Brand, model, year and body type come from the most recent listing of the vehicle, else from its registry data.
 * The pairs of a country and source are kept in memory for a short while (cache-ttl): the report is read often and the
 * data changes slowly.
 */
@ApplicationScoped
public class FiscalStatsService {

    static final List<String> EXPECTED_SCOPES = List.of("BRAND_MODEL_YEAR", "BRAND_MODEL", "BRAND");

    @Inject
    VehicleFiscalValueRepository fiscalValueRepository;

    @Inject
    Instance<MarketPriceSamplePort> samplePorts;

    @Inject
    CurrencyConversionPort currencyConversionPort;

    @ConfigProperty(name = "motoria.vehicle.fiscal-stats.min-samples", defaultValue = "5")
    int minSamples;

    @ConfigProperty(name = "motoria.vehicle.fiscal-stats.cache-ttl", defaultValue = "PT5M")
    Duration cacheTtl;

    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    /** Descriptor of a vehicle for the grouping; brand and model normalized (upper case, no accents). */
    public record Descriptor(String brand, String model, Integer modelYear, String bodyType) {
    }

    /** One vehicle: its descriptor and the ratio market value / fiscal value. Internal, never returned as such. */
    public record Pair(Descriptor descriptor, double ratio) {
    }

    /**
     * @param brand    exact brand (any case or accents); null for any
     * @param model    exact model; null for any
     * @param bodyType body type code; null for any
     */
    public record Filter(String brand, String model, Integer yearFrom, Integer yearTo, String bodyType) {

        boolean matches(Descriptor descriptor) {
            String wantedBrand = normalize(brand);
            String wantedModel = normalize(model);
            String wantedBody = bodyType == null || bodyType.isBlank() ? null : bodyType.trim().toUpperCase(Locale.ROOT);
            return (wantedBrand == null || wantedBrand.equals(descriptor.brand()))
                    && (wantedModel == null || wantedModel.equals(descriptor.model()))
                    && (yearFrom == null || descriptor.modelYear() != null && descriptor.modelYear() >= yearFrom)
                    && (yearTo == null || descriptor.modelYear() != null && descriptor.modelYear() <= yearTo)
                    && (wantedBody == null || wantedBody.equals(descriptor.bodyType()));
        }
    }

    private record Cached(Instant at, int vehiclesWithFiscalValue, List<Descriptor> fiscalDescriptors,
                          List<Pair> pairs) {
    }

    public int minSamples() {
        return Math.max(2, minSamples);
    }

    public FiscalStatsViews.Report report(String countryCode, MarketPriceSource source, GroupBy groupBy, Filter filter) {
        Cached data = load(countryCode, source);
        List<Pair> pairs = data.pairs().stream().filter(pair -> filter.matches(pair.descriptor())).toList();
        int withFiscal = (int) data.fiscalDescriptors().stream().filter(filter::matches).count();
        int min = minSamples();

        Map<FiscalStatsViews.Group, List<Double>> grouped = new LinkedHashMap<>();
        for (Pair pair : pairs) {
            FiscalStatsViews.Group key = groupKey(pair.descriptor(), groupBy);
            if (key != null) {
                grouped.computeIfAbsent(key, ignored -> new ArrayList<>()).add(pair.ratio());
            }
        }
        List<FiscalStatsViews.Group> groups = new ArrayList<>(grouped.size());
        grouped.forEach((key, ratios) -> groups.add(new FiscalStatsViews.Group(key.brand(), key.model(),
                key.modelYear(), key.yearFrom(), key.yearTo(), key.bodyType(), FiscalStatistics.summarize(ratios, min))));
        groups.sort(Comparator.comparingInt((FiscalStatsViews.Group group) -> group.stats().samples()).reversed()
                .thenComparing(group -> Objects.toString(group.brand(), ""))
                .thenComparing(group -> Objects.toString(group.model(), ""))
                .thenComparing(group -> group.modelYear() == null ? 0 : group.modelYear())
                .thenComparing(group -> group.yearFrom() == null ? 0 : group.yearFrom())
                .thenComparing(group -> Objects.toString(group.bodyType(), "")));

        List<Double> all = pairs.stream().map(Pair::ratio).toList();
        FiscalStatistics.Summary overall = FiscalStatistics.summarize(all, min);
        return new FiscalStatsViews.Report(countryCode, source, groupBy, min, currencyConversionPort.colonesPerDollar(),
                FiscalStatistics.MIN_RATIO, FiscalStatistics.MAX_RATIO, withFiscal, pairs.size(), overall.excluded(),
                overall, groups, FiscalStatistics.histogram(all, min));
    }

    /**
     * Expected market / fiscal relation for a vehicle like this one (D5): the narrowest group (brand, model and year;
     * brand and model; brand) that reaches the minimum, with closing prices first and published prices otherwise.
     */
    public Optional<FiscalDeviation> expectedDeviation(String countryCode, String brand, String model,
                                                       Integer modelYear) {
        String wantedBrand = normalize(brand);
        if (wantedBrand == null) {
            return Optional.empty();
        }
        String wantedModel = normalize(model);
        for (String scope : EXPECTED_SCOPES) {
            if (!"BRAND".equals(scope) && wantedModel == null || "BRAND_MODEL_YEAR".equals(scope) && modelYear == null) {
                continue;
            }
            for (MarketPriceSource source : List.of(MarketPriceSource.CLOSING, MarketPriceSource.LISTING)) {
                List<Double> ratios = load(countryCode, source).pairs().stream()
                        .filter(pair -> wantedBrand.equals(pair.descriptor().brand()))
                        .filter(pair -> "BRAND".equals(scope) || wantedModel.equals(pair.descriptor().model()))
                        .filter(pair -> !"BRAND_MODEL_YEAR".equals(scope)
                                || modelYear.equals(pair.descriptor().modelYear()))
                        .map(Pair::ratio)
                        .toList();
                FiscalStatistics.Summary summary = FiscalStatistics.summarize(ratios, minSamples());
                if (summary.enoughSamples()) {
                    return Optional.of(new FiscalDeviation(scope, source, summary.samples(),
                            BigDecimal.valueOf(summary.medianRatio()), BigDecimal.valueOf(summary.p25Ratio()),
                            BigDecimal.valueOf(summary.p75Ratio())));
                }
            }
        }
        return Optional.empty();
    }

    /** Forgets the pairs in memory (a new fiscal value was stored). */
    public void invalidate() {
        cache.clear();
    }

    private Cached load(String countryCode, MarketPriceSource source) {
        String key = countryCode + "|" + source;
        Cached cached = cache.get(key);
        Instant now = Instant.now();
        if (cached != null && cached.at().plus(cacheTtl).isAfter(now)) {
            return cached;
        }
        Cached fresh = compute(countryCode, source, now);
        cache.put(key, fresh);
        return fresh;
    }

    private Cached compute(String countryCode, MarketPriceSource source, Instant now) {
        List<LatestFiscalValue> fiscalValues = fiscalValueRepository.latestPerVehicle(countryCode);
        List<MarketPriceSample> listings = samples(countryCode, MarketPriceSource.LISTING);
        Map<UUID, MarketPriceSample> latestListing = latestByVehicle(listings, Map.of());
        Map<UUID, UUID> vehicleOfListing = new HashMap<>();
        for (MarketPriceSample listing : listings) {
            if (listing.listingId() != null && listing.vehicleId() != null) {
                vehicleOfListing.put(listing.listingId(), listing.vehicleId());
            }
        }

        Map<UUID, MarketPriceSample> market = switch (source) {
            case LISTING -> latestListing;
            case CLOSING -> latestByVehicle(samples(countryCode, MarketPriceSource.CLOSING), vehicleOfListing);
            case REFERENCE -> Map.of();
        };
        Map<String, List<BigDecimal>> references = new HashMap<>();
        if (source == MarketPriceSource.REFERENCE) {
            for (MarketPriceSample reference : samples(countryCode, MarketPriceSource.REFERENCE)) {
                BigDecimal colones = currencyConversionPort.toColones(reference.price(), reference.currency());
                String brand = normalize(reference.brand());
                String model = normalize(reference.model());
                if (colones != null && brand != null && model != null && reference.modelYear() != null) {
                    references.computeIfAbsent(brand + "|" + model + "|" + reference.modelYear(),
                            ignored -> new ArrayList<>()).add(colones);
                }
            }
        }

        List<Descriptor> descriptors = new ArrayList<>(fiscalValues.size());
        List<Pair> pairs = new ArrayList<>();
        for (LatestFiscalValue fiscal : fiscalValues) {
            Descriptor descriptor = describe(fiscal, latestListing.get(fiscal.vehicleId()));
            descriptors.add(descriptor);
            BigDecimal marketColones;
            if (source == MarketPriceSource.REFERENCE) {
                marketColones = descriptor.brand() == null || descriptor.model() == null || descriptor.modelYear() == null
                        ? null
                        : median(references.get(descriptor.brand() + "|" + descriptor.model() + "|"
                                + descriptor.modelYear()));
            } else {
                MarketPriceSample sample = market.get(fiscal.vehicleId());
                marketColones = sample == null ? null
                        : currencyConversionPort.toColones(sample.price(), sample.currency());
            }
            if (marketColones != null && marketColones.signum() > 0) {
                pairs.add(new Pair(descriptor,
                        marketColones.divide(fiscal.amountCrc(), MathContext.DECIMAL64).doubleValue()));
            }
        }
        return new Cached(now, fiscalValues.size(), List.copyOf(descriptors), List.copyOf(pairs));
    }

    private List<MarketPriceSample> samples(String countryCode, MarketPriceSource source) {
        List<MarketPriceSample> samples = new ArrayList<>();
        for (MarketPriceSamplePort port : samplePorts) {
            if (port.source() == source) {
                samples.addAll(port.samples(countryCode));
            }
        }
        return samples;
    }

    /** Most recent sample of each vehicle; a sample without vehicle finds it through its listing. */
    static Map<UUID, MarketPriceSample> latestByVehicle(List<MarketPriceSample> samples, Map<UUID, UUID> vehicleOfListing) {
        Map<UUID, MarketPriceSample> latest = new HashMap<>();
        for (MarketPriceSample sample : samples) {
            UUID vehicleId = sample.vehicleId() != null ? sample.vehicleId()
                    : sample.listingId() == null ? null : vehicleOfListing.get(sample.listingId());
            if (vehicleId == null || sample.price() == null || sample.price().signum() <= 0) {
                continue;
            }
            latest.merge(vehicleId, sample, (current, candidate) -> isAfter(candidate, current) ? candidate : current);
        }
        return latest;
    }

    private static boolean isAfter(MarketPriceSample candidate, MarketPriceSample current) {
        if (candidate.observedOn() == null) {
            return false;
        }
        return current.observedOn() == null || candidate.observedOn().isAfter(current.observedOn());
    }

    static Descriptor describe(LatestFiscalValue fiscal, MarketPriceSample listing) {
        String brand = listing != null && normalize(listing.brand()) != null ? normalize(listing.brand())
                : normalize(fiscal.brand());
        String model = listing != null && normalize(listing.model()) != null ? normalize(listing.model())
                : normalize(fiscal.model());
        Integer year = listing != null && listing.modelYear() != null ? listing.modelYear() : fiscal.modelYear();
        String body = listing == null || listing.bodyType() == null || listing.bodyType().isBlank() ? null
                : listing.bodyType().trim().toUpperCase(Locale.ROOT);
        return new Descriptor(brand, model, year, body);
    }

    static FiscalStatsViews.Group groupKey(Descriptor descriptor, GroupBy groupBy) {
        return switch (groupBy) {
            case BRAND -> descriptor.brand() == null ? null
                    : new FiscalStatsViews.Group(descriptor.brand(), null, null, null, null, null, null);
            case BRAND_MODEL -> descriptor.brand() == null || descriptor.model() == null ? null
                    : new FiscalStatsViews.Group(descriptor.brand(), descriptor.model(), null, null, null, null, null);
            case BRAND_MODEL_YEAR -> descriptor.brand() == null || descriptor.model() == null
                    || descriptor.modelYear() == null ? null
                    : new FiscalStatsViews.Group(descriptor.brand(), descriptor.model(), descriptor.modelYear(), null,
                            null, null, null);
            case YEAR -> descriptor.modelYear() == null ? null
                    : new FiscalStatsViews.Group(null, null, descriptor.modelYear(), null, null, null, null);
            case YEAR_RANGE -> {
                if (descriptor.modelYear() == null) {
                    yield null;
                }
                int from = descriptor.modelYear() - Math.floorMod(descriptor.modelYear(), 5);
                yield new FiscalStatsViews.Group(null, null, null, from, from + 4, null, null);
            }
            case BODY_TYPE -> descriptor.bodyType() == null ? null
                    : new FiscalStatsViews.Group(null, null, null, null, null, descriptor.bodyType(), null);
        };
    }

    static BigDecimal median(List<BigDecimal> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        List<Double> sorted = values.stream().map(BigDecimal::doubleValue).sorted().toList();
        return BigDecimal.valueOf(FiscalStatistics.percentile(sorted, 0.5));
    }

    /** Upper case, without accents, with single spaces instead of spaces, hyphens or underscores; null when blank. */
    static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String plain = Normalizer.normalize(value.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return plain.toUpperCase(Locale.ROOT).replaceAll("[\\s_-]+", " ");
    }
}
