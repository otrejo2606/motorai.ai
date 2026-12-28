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
 * @param sandbox       true when the payment can be simulated (development sandbox or the OmniaBrain demo simulator)
 * @param invoiceKey    electronic invoice issued by OmniaBrain for the payment (add-integracion-omniabrain D3)
 * @param creditNoteKey credit note issued for the refund
 * @param checkoutForm  true when the checkout is a signed form POST (CyberSource Secure Acceptance): the portal asks
 *                      {@code POST /payments/charges/{id}/checkout-form} for the fields and posts them
 */
public record ChargeResponse(UUID id, ChargePurpose purpose, UUID referenceId, ChargeStatus status, BigDecimal amount,
                             String currency, String description, String checkoutUrl, Instant expiresAt,
                             Instant paidAt, Instant refundedAt, boolean sandbox, Instant createdAt,
                             String provider, String invoiceKey, String invoiceUrl, String creditNoteKey,
                             String creditNoteUrl, boolean checkoutForm) {

    public static ChargeResponse of(Charge charge) {
        return of(charge, "sandbox".equals(charge.getProvider()));
    }

    public static ChargeResponse of(Charge charge, boolean simulated) {
        return of(charge, simulated, false);
    }

    public static ChargeResponse of(Charge charge, boolean simulated, boolean checkoutForm) {
        return new ChargeResponse(charge.getId(), charge.getPurpose(), charge.getReferenceId(), charge.getStatus(),
                charge.getAmount(), charge.getCurrency(), charge.getDescription(),
                charge.getStatus() == ChargeStatus.PENDING ? charge.getCheckoutUrl() : null, charge.getExpiresAt(),
                charge.getPaidAt(), charge.getRefundedAt(), simulated, charge.getCreatedAt(), charge.getProvider(),
                charge.getInvoiceKey(), charge.getInvoiceUrl(), charge.getCreditNoteKey(), charge.getCreditNoteUrl(),
                checkoutForm && charge.getStatus() == ChargeStatus.PENDING);
    }
}
