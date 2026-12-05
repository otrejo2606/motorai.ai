package ai.motoria.partner.domain;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/**
 * Data the partner (or the administrator) can edit. Validated by the request DTOs and by {@link Partner}.
 */
public record PartnerProfile(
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
        List<DayOfWeek> workingDays) {
}
