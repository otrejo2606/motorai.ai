package ai.motoria.common.port;

import ai.motoria.common.domain.ChargePurpose;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * One-off charges collected by OmniaBrain (add-integracion-omniabrain, design D3), implemented by the omniabrain module
 * and used by the payment module's OmniaBrain gateway. Calls are synchronous: the payer needs the payment link now.
 */
public interface ExternalChargePort {

    /** Integration enabled: the OmniaBrain payment gateway may be selected. */
    boolean enabled();

    /** The simulator adapter is active: the portal may offer a clearly marked demo payment. */
    boolean simulated();

    ChargeLink requestCharge(ChargeOrder order);

    /** @return true when OmniaBrain accepted the refund; false leaves it pending (manual mode, error) to retry */
    boolean refundCharge(RefundOrder order);

    /** Simulator only: emits the signed «charge paid» (or failed) webhook for a pending charge. */
    void simulatePayment(UUID chargeId, boolean succeed);

    record ChargeOrder(UUID chargeId, ChargePurpose purpose, UUID payerId, BigDecimal amount, String currency,
                       String description, String returnUrl) {
    }

    /** @param externalChargeId OmniaBrain's id of the charge; paymentUrl where the payer pays */
    record ChargeLink(String externalChargeId, String paymentUrl) {
    }

    record RefundOrder(UUID chargeId, String externalChargeId, BigDecimal amount, String currency) {
    }
}
