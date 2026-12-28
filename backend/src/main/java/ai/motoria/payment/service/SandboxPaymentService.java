package ai.motoria.payment.service;

import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.payment.domain.Charge;
import ai.motoria.payment.domain.ChargeStatus;
import ai.motoria.payment.dto.ChargeResponse;
import ai.motoria.payment.exception.PaymentErrorCodes;
import ai.motoria.common.port.ExternalChargePort;
import ai.motoria.payment.integration.OmniaBrainPaymentGateway;
import ai.motoria.payment.integration.PaymentGateway;
import ai.motoria.payment.integration.SandboxPaymentGateway;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.UUID;

/**
 * Simulated payment of the development provider: the payer presses «Pagar» on the portal page and the same event a real
 * provider would send is processed. Unavailable unless the active provider is the sandbox, which production refuses.
 */
@ApplicationScoped
public class SandboxPaymentService {

    @Inject
    PaymentGateways gateways;

    @Inject
    PaymentQueryService queries;

    @Inject
    ChargeService chargeService;

    @Inject
    ExternalChargePort externalCharges;

    public ChargeResponse complete(UUID chargeId, boolean succeed) {
        PaymentGateway active = gateways.active().filter(PaymentGateway::simulated)
                .orElseThrow(() -> new NotFoundException(PaymentErrorCodes.PAYMENT_CHARGE_NOT_FOUND, "Charge not found"));
        if (OmniaBrainPaymentGateway.NAME.equals(active.name())) {
            // add-integracion-omniabrain demo: the simulator emits the same signed webhook OmniaBrain would send.
            Charge charge = queries.own(chargeId);
            if (!OmniaBrainPaymentGateway.NAME.equals(charge.getProvider()) || charge.getStatus() != ChargeStatus.PENDING) {
                throw new InvalidStateException(PaymentErrorCodes.PAYMENT_CHARGE_INVALID_STATE, "The charge is not pending");
            }
            externalCharges.simulatePayment(charge.getId(), succeed);
            return queries.get(chargeId);
        }
        Charge charge = queries.own(chargeId);
        if (!SandboxPaymentGateway.NAME.equals(charge.getProvider()) || charge.getStatus() != ChargeStatus.PENDING) {
            throw new InvalidStateException(PaymentErrorCodes.PAYMENT_CHARGE_INVALID_STATE, "The charge is not pending");
        }
        chargeService.process(SandboxPaymentGateway.NAME, new PaymentGateway.GatewayEvent("sbx_evt_" + UUID.randomUUID(),
                succeed ? PaymentGateway.EventType.PAID : PaymentGateway.EventType.FAILED, charge.getId(),
                charge.getProviderRef(), charge.getAmount(), charge.getCurrency()));
        return queries.get(chargeId);
    }
}
