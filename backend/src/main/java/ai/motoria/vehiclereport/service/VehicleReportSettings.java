package ai.motoria.vehiclereport.service;

import ai.motoria.vehiclereport.domain.HealthyMileage;
import ai.motoria.vehiclereport.domain.ReviewMileageCheck;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.text.Normalizer;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Configuration of the «Informe Motoria» (motoria.vehicle-report.* and motoria.vehicle.healthy-mileage.*). */
@ApplicationScoped
public class VehicleReportSettings {

    @ConfigProperty(name = "motoria.vehicle-report.country", defaultValue = "CR")
    String country = "CR";

    @ConfigProperty(name = "motoria.vehicle-report.zone", defaultValue = "America/Costa_Rica")
    String zone = "America/Costa_Rica";

    /** A mileage this much lower than an earlier one is still not an inconsistency (rounding, reading differences). */
    @ConfigProperty(name = "motoria.vehicle-report.mileage-tolerance-km", defaultValue = "1000")
    int mileageToleranceKm = 1000;

    /**
     * Most kilometers a vehicle is expected to run in a year: a declared mileage above the card of the technical
     * review by more than this (for the time elapsed since the review) gets a soft «revise el dato». An ASSUMPTION to
     * calibrate with real data of Costa Rica; 0 or less turns the notice off.
     */
    @ConfigProperty(name = "motoria.vehicle-report.mileage-max-km-per-year", defaultValue = "40000")
    int mileageMaxKmPerYear = 40000;

    /**
     * Words that, found in an annotation of the registry, mark it as a possible collision. EMPTY by default: without
     * them the annotations are shown as they are and nothing is classified.
     */
    @ConfigProperty(name = "motoria.vehicle-report.registry.collision-keywords")
    Optional<List<String>> collisionKeywords = Optional.empty();

    /** Master switch of the calls to the NHTSA (off in tests). The demo provider never calls out. */
    @ConfigProperty(name = "motoria.vehicle-report.nhtsa.enabled", defaultValue = "true")
    boolean nhtsaEnabled = true;

    @ConfigProperty(name = "motoria.vehicle-report.vin.cache-days", defaultValue = "30")
    int vinCacheDays = 30;

    @ConfigProperty(name = "motoria.vehicle-report.vin.failure-retry", defaultValue = "PT1H")
    Duration vinFailureRetry = Duration.ofHours(1);

    /** New VINs asked to the provider per day, whoever reads the reports (0 or less: none). */
    @ConfigProperty(name = "motoria.vehicle-report.vin.daily-budget", defaultValue = "2000")
    int vinDailyBudget = 2000;

    // «Kilometraje saludable»: the averages are an ASSUMPTION to calibrate with real data of Costa Rica.
    @ConfigProperty(name = "motoria.vehicle.healthy-mileage.min-sample", defaultValue = "30")
    int healthyMinSample = 30;

    @ConfigProperty(name = "motoria.vehicle.healthy-mileage.car.km-per-year", defaultValue = "15000")
    double healthyCarKmPerYear = 15000;

    @ConfigProperty(name = "motoria.vehicle.healthy-mileage.motorcycle.km-per-year", defaultValue = "6000")
    double healthyMotorcycleKmPerYear = 6000;

    @ConfigProperty(name = "motoria.vehicle.healthy-mileage.commercial.km-per-year", defaultValue = "25000")
    double healthyCommercialKmPerYear = 25000;

    @ConfigProperty(name = "motoria.vehicle.healthy-mileage.low-factor", defaultValue = "0.5")
    double healthyLowFactor = 0.5;

    @ConfigProperty(name = "motoria.vehicle.healthy-mileage.high-factor", defaultValue = "1.5")
    double healthyHighFactor = 1.5;

    @ConfigProperty(name = "motoria.vehicle.healthy-mileage.suspicious-factor", defaultValue = "0.4")
    double healthySuspiciousFactor = 0.4;

    @ConfigProperty(name = "motoria.vehicle.healthy-mileage.suspicious-min-age-years", defaultValue = "3")
    double healthySuspiciousMinAge = 3;

    @ConfigProperty(name = "motoria.vehicle.healthy-mileage.sample-ttl", defaultValue = "PT30M")
    Duration healthySampleTtl = Duration.ofMinutes(30);

    public String country() {
        return country;
    }

    public ZoneId zone() {
        return ZoneId.of(zone);
    }

    public int mileageToleranceKm() {
        return mileageToleranceKm;
    }

    public boolean nhtsaEnabled() {
        return nhtsaEnabled;
    }

    public Duration vinCacheTime() {
        return Duration.ofDays(Math.max(1, vinCacheDays));
    }

    public Duration vinFailureRetry() {
        return vinFailureRetry;
    }

    public int vinDailyBudget() {
        return vinDailyBudget;
    }

    public Duration healthySampleTtl() {
        return healthySampleTtl;
    }

    public ReviewMileageCheck.Settings reviewMileage() {
        return new ReviewMileageCheck.Settings(mileageToleranceKm, mileageMaxKmPerYear);
    }

    public HealthyMileage.Settings healthyMileage(HealthyMileage.Segment segment) {
        double average = switch (segment) {
            case MOTORCYCLE -> healthyMotorcycleKmPerYear;
            case COMMERCIAL -> healthyCommercialKmPerYear;
            case CAR -> healthyCarKmPerYear;
        };
        return new HealthyMileage.Settings(average, healthyLowFactor, healthyHighFactor, healthyMinSample,
                healthySuspiciousFactor, healthySuspiciousMinAge);
    }

    /** Whether a registry text contains one of the configured collision words (accents and case ignored). */
    public boolean mentionsCollision(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String folded = fold(text);
        return collisionKeywords.orElse(List.of()).stream()
                .map(VehicleReportSettings::fold)
                .anyMatch(keyword -> !keyword.isBlank() && folded.contains(keyword));
    }

    static String fold(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }
}
