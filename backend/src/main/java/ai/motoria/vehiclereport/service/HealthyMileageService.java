package ai.motoria.vehiclereport.service;

import ai.motoria.common.port.VehicleListingHistoryPort;
import ai.motoria.common.port.VehicleListingHistoryPort.MileageSample;
import ai.motoria.vehiclereport.domain.HealthyMileage;
import ai.motoria.vehiclereport.domain.HealthyMileage.Basis;
import ai.motoria.vehiclereport.domain.HealthyMileage.Rates;
import ai.motoria.vehiclereport.domain.HealthyMileage.Sample;
import ai.motoria.vehiclereport.domain.HealthyMileage.Segment;
import ai.motoria.vehiclereport.dto.VehicleReportViews;
import ai.motoria.vehiclereport.dto.VehicleReportViews.Meta;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * «Kilometraje saludable» of a vehicle against Motoria's own published and sold listings (add-informe-vehiculo, design
 * D8), from the most specific group with enough vehicles to the most general: same make, model and year; same body
 * type (or segment) and similar age; the whole segment; and, without enough listings, the configured yearly average.
 * The listings are read once and kept in memory for a while (motoria.vehicle.healthy-mileage.sample-ttl).
 */
@ApplicationScoped
public class HealthyMileageService {

    static final String SOURCE = "MOTORIA";
    static final int BAND_YEARS = 15;

    /**
     * @param km       latest mileage Motoria has of the vehicle; null when unknown
     * @param kmSource LISTING_DECLARED, INSPECTION_MEASURED or TECHNICAL_REVIEW
     * @param ownListingMileage mileage of the vehicle's own published or sold listing, which is then left out of the
     *                          group (a vehicle is not compared with itself); null when it has none
     */
    public record Subject(String category, String bodyType, String brand, String model, Integer modelYear, Integer km,
                          String kmSource, Instant kmAt, Integer ownListingMileage) {

        /** A vehicle with no listing of its own among the published and sold ones. */
        public Subject(String category, String bodyType, String brand, String model, Integer modelYear, Integer km,
                       String kmSource, Instant kmAt) {
            this(category, bodyType, brand, model, modelYear, km, kmSource, kmAt, null);
        }
    }

    private record Cached(List<MileageSample> samples, Instant loadedAt) {
    }

    @Inject
    VehicleListingHistoryPort listingHistoryPort;

    @Inject
    VehicleReportSettings settings;

    private volatile Cached cached;

    public VehicleReportViews.HealthyMileageView assess(Subject subject) {
        Segment segment = Segment.of(subject.category());
        HealthyMileage.Settings rules = settings.healthyMileage(segment);
        int year = LocalDate.now(settings.zone()).getYear();
        List<MileageSample> ofSegment = withoutOwn(samples().stream()
                .filter(sample -> Segment.of(sample.category()) == segment).toList(), subject);

        String comparedBodyType = null;
        Integer comparedAge = null;
        Optional<Rates> rates = Optional.empty();
        Integer modelYear = subject.modelYear();
        if (modelYear != null && subject.brand() != null && subject.model() != null) {
            String brand = fold(subject.brand());
            String model = fold(subject.model());
            rates = rates(ofSegment, sample -> sample.modelYear() == modelYear && brand.equals(fold(sample.brand()))
                    && model.equals(fold(sample.model())), rules, Basis.MODEL_YEAR);
        }
        if (rates.isEmpty() && modelYear != null) {
            String bodyType = subject.bodyType() == null || "OTHER".equals(subject.bodyType()) ? null
                    : subject.bodyType();
            rates = rates(ofSegment, sample -> Math.abs(sample.modelYear() - modelYear) <= 1
                    && (bodyType == null || bodyType.equals(sample.bodyType())), rules, Basis.BODY_AGE);
            if (rates.isPresent()) {
                comparedBodyType = bodyType;
                comparedAge = Math.max(0, year - modelYear);
            }
        }
        if (rates.isEmpty()) {
            rates = rates(ofSegment, sample -> true, rules, Basis.SEGMENT);
        }
        Rates used = rates.orElseGet(() -> HealthyMileage.configured(rules, ofSegment.size()));
        HealthyMileage.Assessment assessment = HealthyMileage.assess(subject.km(), modelYear, year, used, rules,
                BAND_YEARS);

        Meta meta;
        if (assessment.classification() != null) {
            meta = Meta.available(SOURCE, subject.kmAt());
        } else {
            meta = Meta.noData(SOURCE, null, modelYear == null ? "MODEL_YEAR_UNKNOWN" : "MILEAGE_UNKNOWN");
        }
        boolean sameModel = used.basis() == Basis.MODEL_YEAR;
        Long kmPerYear = subject.km() == null || assessment.ageYears() == null ? null
                : Math.round(subject.km() / assessment.ageYears());
        return new VehicleReportViews.HealthyMileageView(meta,
                assessment.classification() == null ? null : assessment.classification().name(), subject.km(),
                subject.km() == null ? null : subject.kmSource(), modelYear, assessment.ageYears(), kmPerYear,
                assessment.low(), assessment.median(), assessment.high(), used.basis().name(), used.sampleSize(),
                rules.minSample(), segment.name(), sameModel ? subject.brand() : null,
                sameModel ? subject.model() : null, sameModel ? modelYear : null, comparedBodyType, comparedAge,
                assessment.band().stream()
                        .map(point -> new VehicleReportViews.BandPoint(point.ageYears(), point.low(), point.median(),
                                point.high()))
                        .toList());
    }

    /** The samples carry no listing id (they are anonymous): the vehicle's own listing is found by its data. */
    private static List<MileageSample> withoutOwn(List<MileageSample> samples, Subject subject) {
        if (subject.ownListingMileage() == null || subject.modelYear() == null) {
            return samples;
        }
        String brand = fold(subject.brand());
        String model = fold(subject.model());
        List<MileageSample> rest = new java.util.ArrayList<>(samples);
        for (int index = 0; index < rest.size(); index++) {
            MileageSample sample = rest.get(index);
            if (sample.mileage() == subject.ownListingMileage() && sample.modelYear() == subject.modelYear()
                    && brand.equals(fold(sample.brand())) && model.equals(fold(sample.model()))) {
                rest.remove(index);
                break;
            }
        }
        return rest;
    }

    private static Optional<Rates> rates(List<MileageSample> samples, Predicate<MileageSample> group,
                                         HealthyMileage.Settings rules, Basis basis) {
        List<Sample> chosen = samples.stream().filter(group)
                .map(sample -> new Sample(HealthyMileage.age(sample.modelYear(), sample.observedYear()),
                        sample.mileage()))
                .toList();
        return HealthyMileage.fromSample(chosen, rules.minSample(), basis);
    }

    private List<MileageSample> samples() {
        Cached current = cached;
        Instant now = Instant.now();
        if (current != null && current.loadedAt().plus(settings.healthySampleTtl()).isAfter(now)) {
            return current.samples();
        }
        try {
            List<MileageSample> loaded = listingHistoryPort.mileageSamples(settings.country());
            cached = new Cached(loaded == null ? List.of() : List.copyOf(loaded), now);
            return cached.samples();
        } catch (RuntimeException exception) {
            Log.warnv("Mileage samples not available: {0}", exception.getClass().getSimpleName());
            return current == null ? List.of() : current.samples();
        }
    }

    private static String fold(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
