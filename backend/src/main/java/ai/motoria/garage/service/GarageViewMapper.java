package ai.motoria.garage.service;

import ai.motoria.garage.domain.GarageCar;
import ai.motoria.garage.domain.GarageReminder;
import ai.motoria.garage.domain.GarageReport;
import ai.motoria.garage.domain.GarageReportKind;
import ai.motoria.garage.dto.GarageViews;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** Views of «Mi Garaje». */
final class GarageViewMapper {

    private GarageViewMapper() {
    }

    static GarageViews.Car car(GarageCar car, List<GarageReport> reports, GarageReminder reminder, LocalDate today,
                               int daysBefore) {
        return new GarageViews.Car(car.getId(), car.getPlate(), car.getMakeCode(), car.getModelCode(), car.getBrand(),
                car.getModel(), car.getModelYear(), car.getNickname(), car.getMileage(),
                insurance(car, reminder, today, daysBefore),
                reports.stream().filter(report -> !report.isRemoved()).map(GarageViewMapper::report).toList(),
                car.getCreatedAt(), car.getTireSize());
    }

    static GarageViews.Insurance insurance(GarageCar car, GarageReminder reminder, LocalDate today, int daysBefore) {
        LocalDate expiresOn = car.getInsuranceExpiresOn();
        if (expiresOn == null) {
            return null;
        }
        Instant sentAt = reminder != null && expiresOn.equals(reminder.getDueOn()) ? reminder.getSentAt() : null;
        return new GarageViews.Insurance(expiresOn, car.getInsurer(), car.getInsuranceStatus(),
                car.insuranceCurrent(today), ChronoUnit.DAYS.between(today, expiresOn), car.getPolicyNumber(),
                car.getPolicyStartsOn(), car.getInsuranceVerifiedAt(), expiresOn.minusDays(daysBefore), sentAt);
    }

    static GarageViews.Report report(GarageReport report) {
        return new GarageViews.Report(report.getId(), report.getKind(), report.getSourceId(), report.getCode(),
                report.getLevel(), report.getReportDate(), report.getSavedBy(), link(report.getKind(),
                report.getSourceId().toString()));
    }

    /** Portal path of the report: the report keeps the access rules of its module. */
    static String link(GarageReportKind kind, String sourceId) {
        return switch (kind) {
            case VERIFICATION -> "/mis-verificaciones/" + sourceId + "/informe";
            case INSPECTION -> "/inspections/" + sourceId + "/report";
        };
    }
}
