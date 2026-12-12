package ai.motoria.payment.dto;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.payment.domain.Charge;
import ai.motoria.payment.domain.ChargeStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * A charge as the payer (or the backoffice) sees it. The checkout URL only while it can still be paid.
 *
 * @param sandbox true when the charge belongs to the development provider (the portal shows a simulated payment)
 */
public record ChargeResponse(UUID id, ChargePurpose purpose, UUID referenceId, ChargeStatus status, BigDecimal amount,
                             String currency, String description, String checkoutUrl, Instant expiresAt,
                             Instant paidAt, Instant refundedAt, boolean sandbox, Instant createdAt) {

    public static ChargeResponse of(Charge charge) {
        return new ChargeResponse(charge.getId(), charge.getPurpose(), charge.getReferenceId(), charge.getStatus(),
                charge.getAmount(), charge.getCurrency(), charge.getDescription(),
                charge.getStatus() == ChargeStatus.PENDING ? charge.getCheckoutUrl() : null, charge.getExpiresAt(),
                charge.getPaidAt(), charge.getRefundedAt(), "sandbox".equals(charge.getProvider()), charge.getCreatedAt());
    }
}
