package ai.motoria.partner.dto;

import ai.motoria.partner.domain.PartnerKind;
import ai.motoria.partner.domain.PartnerOffering;
import ai.motoria.partner.domain.PartnerStatus;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Full partner view for the applicant and the administrator.
 */
public record PartnerResponse(
        UUID id,
        String legalName,
        String legalId,
        PartnerKind kind,
        String countryCode,
        String province,
        String address,
        BigDecimal latitude,
        BigDecimal longitude,
        int geofenceRadiusMeters,
        String phone,
        String email,
        List<PartnerOffering> services,
        int dailyCapacity,
        int bays,
        int slotMinutes,
        LocalTime openingTime,
        LocalTime closingTime,
        List<DayOfWeek> workingDays,
        PartnerStatus status,
        boolean documentsVerified,
        Instant protocolTrainedAt,
        String approvedBy,
        Instant approvedAt,
        String suspensionReason,
        boolean qualityAlert,
        Instant qualityAlertAt,
        Instant createdAt) {
}
