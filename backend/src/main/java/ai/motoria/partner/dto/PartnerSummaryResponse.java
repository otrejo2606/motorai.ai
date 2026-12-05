package ai.motoria.partner.dto;

import ai.motoria.partner.domain.PartnerKind;
import ai.motoria.partner.domain.PartnerOffering;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Public directory entry of an ACTIVE partner (no legal id, no contact data).
 */
public record PartnerSummaryResponse(
        UUID id,
        String name,
        PartnerKind kind,
        String province,
        String address,
        BigDecimal latitude,
        BigDecimal longitude,
        List<PartnerOffering> services,
        LocalTime openingTime,
        LocalTime closingTime,
        List<DayOfWeek> workingDays,
        int slotMinutes) {
}
