package ai.motoria.assistedsale.dto;

import ai.motoria.assistedsale.domain.AssistedSaleStatus;
import ai.motoria.assistedsale.domain.CommissionChargeStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Views of the assisted sale (add-plan-maestro-comercial D6). */
public final class AssistedSaleViews {

    private AssistedSaleViews() {
    }

    /** Terms the seller reads before asking (and that the calculator of the portal applies). */
    public record Terms(boolean enabled, String version, String currency, int attributionDays, BigDecimal credit,
                        Rate privateSeller, Rate dealer, BigDecimal usdCrcRate) {
    }

    public record Rate(BigDecimal rate, BigDecimal minFee, BigDecimal maxFee) {
    }

    /**
     * A request. {@code leads} (name and phone of buyers) only for the backoffice; the seller gets {@code leadCount}.
     * {@code checkoutUrl}: where the seller pays the commission while the charge is PENDING.
     */
    public record Sale(UUID id, UUID listingId, String listingCode, String listingTitle, UUID sellerId,
                       String sellerKind, AssistedSaleStatus status, String termsVersion, Instant termsAcceptedAt,
                       BigDecimal rate, BigDecimal minFee, BigDecimal maxFee, String currency, int attributionDays,
                       BigDecimal credit, Instant createdAt, Instant acceptedAt, Instant closedAt,
                       BigDecimal finalPrice, String finalCurrency, BigDecimal exchangeRate, BigDecimal finalPriceFee,
                       String evidence, UUID buyerLeadId, Boolean attributed, Boolean creditApplied,
                       BigDecimal grossFee, BigDecimal commission, CommissionChargeStatus chargeStatus,
                       UUID chargeId, String checkoutUrl, Instant cancelledAt, String cancelReason, long leadCount,
                       List<Lead> leads) {
    }

    public record Lead(UUID id, String name, String phone, LocalDate introducedOn, boolean priorContact, String note,
                       LocalDate attributableUntil) {
    }
}
