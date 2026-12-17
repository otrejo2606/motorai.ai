package ai.motoria.partner.mapper;

import ai.motoria.common.port.PartnerAppointmentSnapshot;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.partner.domain.Appointment;
import ai.motoria.partner.domain.Partner;
import ai.motoria.partner.domain.PartnerOperator;
import ai.motoria.partner.domain.PartnerProfile;
import ai.motoria.partner.domain.PartnerQualityPolicy;
import ai.motoria.partner.dto.OperatorResponse;
import ai.motoria.partner.dto.PartnerAppointmentResponse;
import ai.motoria.partner.dto.PartnerMetricsResponse;
import ai.motoria.partner.dto.PartnerProfileRequest;
import ai.motoria.partner.dto.PartnerResponse;
import ai.motoria.partner.dto.PartnerSummaryResponse;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;

/**
 * Plain mapper of the partner module.
 */
@ApplicationScoped
public class PartnerMapper {

    public static final int DEFAULT_GEOFENCE_METERS = 150;

    public PartnerProfile toProfile(PartnerProfileRequest request) {
        return new PartnerProfile(
                request.legalName().trim(),
                request.legalId().trim(),
                request.kind(),
                request.countryCode(),
                request.province(),
                request.address().trim(),
                request.latitude(),
                request.longitude(),
                request.geofenceRadiusMeters() == null ? DEFAULT_GEOFENCE_METERS : request.geofenceRadiusMeters(),
                request.phone().trim(),
                request.email().trim(),
                request.services(),
                request.dailyCapacity(),
                request.bays(),
                request.slotMinutes(),
                request.openingTime(),
                request.closingTime(),
                request.workingDays());
    }

    public PartnerResponse toResponse(Partner partner) {
        return new PartnerResponse(
                partner.getId(),
                partner.getLegalName(),
                partner.getLegalId(),
                partner.getKind(),
                partner.getCountryCode(),
                partner.getProvince(),
                partner.getAddress(),
                partner.getLatitude(),
                partner.getLongitude(),
                partner.getGeofenceRadiusMeters(),
                partner.getPhone(),
                partner.getEmail(),
                partner.getServiceList(),
                partner.getDailyCapacity(),
                partner.getBays(),
                partner.getSlotMinutes(),
                partner.getOpeningTime(),
                partner.getClosingTime(),
                partner.getWorkingDayList(),
                partner.getStatus(),
                partner.isDocumentsVerified(),
                partner.getProtocolTrainedAt(),
                partner.getApprovedBy(),
                partner.getApprovedAt(),
                partner.getSuspensionReason(),
                partner.isQualityAlert(),
                partner.getQualityAlertAt(),
                partner.getCreatedAt());
    }

    public PartnerSummaryResponse toSummary(Partner partner) {
        return new PartnerSummaryResponse(
                partner.getId(),
                partner.getLegalName(),
                partner.getKind(),
                partner.getProvince(),
                partner.getAddress(),
                partner.getLatitude(),
                partner.getLongitude(),
                partner.getServiceList(),
                partner.getOpeningTime(),
                partner.getClosingTime(),
                partner.getWorkingDayList(),
                partner.getSlotMinutes());
    }

    public OperatorResponse toResponse(PartnerOperator operator) {
        return new OperatorResponse(operator.getUserId(), operator.isActive(), operator.getCreatedAt());
    }

    public PartnerMetricsResponse toResponse(PartnerQualityPolicy.Metrics metrics, int windowDays) {
        return new PartnerMetricsResponse(
                windowDays,
                metrics.completedSessions(),
                metrics.noShows(),
                metrics.cancellations(),
                metrics.photosTotal(),
                metrics.photosRejected(),
                metrics.rejectedRatio(),
                metrics.averageSessionMinutes(),
                metrics.captureAlerts(),
                metrics.alert());
    }

    public PartnerAppointmentResponse toResponse(Appointment appointment, String partnerName,
                                                 Optional<VehicleSnapshot> vehicle) {
        return new PartnerAppointmentResponse(
                appointment.getId(),
                appointment.getPartnerId(),
                partnerName,
                appointment.getInspectionId(),
                appointment.getStartsAt(),
                appointment.getEndsAt(),
                appointment.getService(),
                appointment.getStatus(),
                appointment.getCheckedInAt(),
                appointment.getCompletedAt(),
                vehicle.map(VehicleSnapshot::plate).orElse(null),
                vehicle.flatMap(snapshot -> snapshot.attribute("BRAND")).orElse(null),
                vehicle.flatMap(snapshot -> snapshot.attribute("MODEL")).orElse(null),
                vehicle.flatMap(snapshot -> snapshot.attribute("YEAR")).orElse(null));
    }

    public PartnerAppointmentSnapshot toSnapshot(Appointment appointment, String partnerName) {
        return new PartnerAppointmentSnapshot(
                appointment.getId(),
                appointment.getPartnerId(),
                partnerName,
                appointment.getInspectionId(),
                appointment.getStartsAt(),
                appointment.getEndsAt(),
                appointment.getStatus().name());
    }
}
