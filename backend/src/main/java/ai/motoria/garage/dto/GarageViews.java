package ai.motoria.garage.dto;

import ai.motoria.garage.domain.GarageReportKind;
import ai.motoria.garage.domain.GarageReportSource;
import ai.motoria.garage.domain.InsuranceStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Views of «Mi Garaje» (add-mi-garaje). */
public final class GarageViews {

    private GarageViews() {
    }

    /**
     * @param maxCars            cars a person can register
     * @param reminderDaysBefore days before the expiry when the reminder goes out
     */
    public record Garage(List<Car> cars, Consent consent, int maxCars, int reminderDaysBefore) {
    }

    /**
     * @param currentVersion version of the text shown today; a permission accepted with an older text stays valid
     */
    public record Consent(boolean granted, String textVersion, Instant acceptedAt, Instant withdrawnAt,
                          String currentVersion) {
    }

    public record Car(UUID id, String plate, String makeCode, String modelCode, String brand, String model,
                      Integer modelYear, String nickname, Integer mileage, Insurance insurance, List<Report> reports,
                      Instant createdAt, String tireSize) {

        /** Without the tire size (add-marketplace-accesorios added it at the end). */
        public Car(UUID id, String plate, String makeCode, String modelCode, String brand, String model,
                   Integer modelYear, String nickname, Integer mileage, Insurance insurance, List<Report> reports,
                   Instant createdAt) {
            this(id, plate, makeCode, modelCode, brand, model, modelYear, nickname, mileage, insurance, reports,
                    createdAt, null);
        }
    }

    /**
     * @param status     DECLARED (typed by the owner) or VERIFIED (number and dates checked by the backoffice)
     * @param current    only true for a VERIFIED policy that has not expired: a declared date is never «vigente»
     * @param daysLeft   days until the expiry (negative once expired)
     * @param reminderOn day the reminder goes out (with the permission)
     */
    public record Insurance(LocalDate expiresOn, String insurer, InsuranceStatus status, boolean current, long daysLeft,
                            String policyNumber, LocalDate startsOn, Instant verifiedAt, LocalDate reminderOn,
                            Instant reminderSentAt) {
    }

    /**
     * @param level certification level of an inspection (NOT_CERTIFIED, AI_INSPECTED...) or null
     * @param link  portal path of the report
     */
    public record Report(UUID id, GarageReportKind kind, UUID sourceId, String code, String level, Instant reportDate,
                         GarageReportSource savedBy, String link) {
    }

    public record Summary(long cars, long owners, long withInsurance, long verifiedInsurance, long withReminderConsent,
                          long remindersSent, long whatsappSent, long brokerContacts) {
    }

    public record BackofficeCar(UUID id, String plate, String brand, String model, Integer modelYear, String nickname,
                                String ownerName, Insurance insurance, boolean reminderConsent, long reports,
                                long remindersSent, Instant createdAt) {
    }
}
