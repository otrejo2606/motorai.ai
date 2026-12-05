package ai.motoria.inspection.service;

import ai.motoria.inspection.domain.CostRange;
import ai.motoria.inspection.domain.DamageSeverity;
import ai.motoria.inspection.domain.OdometerPolicy;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Optional;

/**
 * Thresholds, fees and the cost table of the inspection (F2 design D4 and D6; owner gate 0.4). Every value has a
 * default so the application and the tests start without it.
 */
@ApplicationScoped
public class InspectionSettings {

    @ConfigProperty(name = "motoria.inspection.manual-review-default", defaultValue = "true")
    boolean manualReviewDefault;

    @ConfigProperty(name = "motoria.inspection.min-confidence", defaultValue = "0.80")
    double minConfidence;

    @ConfigProperty(name = "motoria.inspection.vin-min-confidence", defaultValue = "0.85")
    double vinMinConfidence;

    @ConfigProperty(name = "motoria.inspection.color-min-confidence", defaultValue = "0.70")
    double colorMinConfidence;

    @ConfigProperty(name = "motoria.inspection.odometer.min-confidence", defaultValue = "0.80")
    double odometerMinConfidence;

    @ConfigProperty(name = "motoria.inspection.odometer.tolerance-km", defaultValue = "500")
    int odometerToleranceKm;

    @ConfigProperty(name = "motoria.inspection.odometer.declared-tolerance-pct", defaultValue = "0.10")
    double odometerDeclaredTolerancePct;

    @ConfigProperty(name = "motoria.inspection.phash.max-distance", defaultValue = "5")
    int phashMaxDistance;

    @ConfigProperty(name = "motoria.inspection.level.obd-max-active-for-certified", defaultValue = "0")
    int obdMaxActiveForCertified;

    @ConfigProperty(name = "motoria.inspection.fee.remote")
    Optional<BigDecimal> remoteFee;

    @ConfigProperty(name = "motoria.inspection.fee.partner")
    Optional<BigDecimal> partnerFee;

    @ConfigProperty(name = "motoria.inspection.currency", defaultValue = "CRC")
    String currency;

    /**
     * Same key the certification module uses to issue the certificate, shown to the seller before requesting.
     */
    @ConfigProperty(name = "motoria.certification.validity", defaultValue = "P90D")
    Duration validity;

    @ConfigProperty(name = "motoria.inspection.cost.minor", defaultValue = "20000-80000")
    String costMinor;

    @ConfigProperty(name = "motoria.inspection.cost.moderate", defaultValue = "80000-300000")
    String costModerate;

    @ConfigProperty(name = "motoria.inspection.cost.severe", defaultValue = "300000-1200000")
    String costSevere;

    @ConfigProperty(name = "motoria.inspection.cost.structural", defaultValue = "1200000-5000000")
    String costStructural;

    public boolean manualReviewDefault() {
        return manualReviewDefault;
    }

    public double minConfidence() {
        return minConfidence;
    }

    public double vinMinConfidence() {
        return vinMinConfidence;
    }

    public double colorMinConfidence() {
        return colorMinConfidence;
    }

    public OdometerPolicy.Settings odometer() {
        return new OdometerPolicy.Settings(odometerMinConfidence, odometerToleranceKm, odometerDeclaredTolerancePct);
    }

    public int phashMaxDistance() {
        return phashMaxDistance;
    }

    public int obdMaxActiveForCertified() {
        return obdMaxActiveForCertified;
    }

    public Optional<BigDecimal> remoteFee() {
        return remoteFee;
    }

    public Optional<BigDecimal> partnerFee() {
        return partnerFee;
    }

    public String currency() {
        return currency;
    }

    public long validityDays() {
        return validity.toDays();
    }

    /**
     * Cost range of a severity from "min-max" in configuration; null when the value is not valid.
     */
    public CostRange cost(DamageSeverity severity) {
        String value = switch (severity) {
            case MINOR -> costMinor;
            case MODERATE -> costModerate;
            case SEVERE -> costSevere;
            case STRUCTURAL -> costStructural;
        };
        return parseRange(value, currency);
    }

    static CostRange parseRange(String value, String currency) {
        if (value == null) {
            return null;
        }
        String[] parts = value.trim().split("-");
        if (parts.length != 2) {
            return null;
        }
        try {
            BigDecimal min = new BigDecimal(parts[0].trim());
            BigDecimal max = new BigDecimal(parts[1].trim());
            if (min.signum() < 0 || max.compareTo(min) < 0) {
                return null;
            }
            return new CostRange(min, max, currency);
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
