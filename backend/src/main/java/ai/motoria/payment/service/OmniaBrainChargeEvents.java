package ai.motoria.payment.service;

import ai.motoria.common.port.ExternalChargeConfirmationPort;
import ai.motoria.payment.domain.Charge;
import ai.motoria.payment.domain.ChargeStatus;
import ai.motoria.payment.domain.ProviderEventOutcome;
import ai.motoria.payment.integration.OmniaBrainPaymentGateway;
import ai.motoria.payment.integration.PaymentGateway;
import ai.motoria.payment.repository.ChargeRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.Optional;

/**
 * Charge events of OmniaBrain (add-integracion-omniabrain, design D3), signed webhooks or an operator's manual record.
 * PAID and FAILED go through {@link ChargeService#process} (same amount checks, refunds and service unlock as any
 * provider); the electronic invoice and the credit note are stored on the charge so the payer can open them.
 */
@ApplicationScoped
public class OmniaBrainChargeEvents implements ExternalChargeConfirmationPort {

    @Inject
    ChargeRepository chargeRepository;

    @Inject
    ChargeService chargeService;

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public String apply(ChargeEvent event) {
        Charge charge = chargeRepository.lock(event.chargeId())
                .filter(found -> OmniaBrainPaymentGateway.NAME.equals(found.getProvider()))
                .orElseThrow(() -> new NoSuchElementException("Unknown OmniaBrain charge " + event.chargeId()));
        Instant now = Instant.now();
        return switch (event.kind()) {
            case PAID -> paid(charge, event);
            case FAILED -> failed(charge, event);
            case REFUNDED -> refunded(charge, event, now);
        };
    }

    private String paid(Charge charge, ChargeEvent event) {
        Optional<ProviderEventOutcome> outcome = chargeService.process(OmniaBrainPaymentGateway.NAME, gatewayEvent(
                charge, event, PaymentGateway.EventType.PAID));
        if (charge.getPaidAt() != null) {
            charge.attachInvoice(event.invoiceKey(), event.documentUrl());
        }
        return outcome.map(Enum::name).orElse("DUPLICATE");
    }

    private String failed(Charge charge, ChargeEvent event) {
        if (charge.getStatus() != ChargeStatus.PENDING && charge.getStatus() != ChargeStatus.FAILED) {
            throw new IllegalStateException("A charge in status " + charge.getStatus() + " cannot fail");
        }
        return chargeService.process(OmniaBrainPaymentGateway.NAME, gatewayEvent(charge, event,
                PaymentGateway.EventType.FAILED)).map(Enum::name).orElse("DUPLICATE");
    }

    private String refunded(Charge charge, ChargeEvent event, Instant now) {
        switch (charge.getStatus()) {
            case PAID -> {
                // Refunded in OmniaBrain (for example a dispute settled there): Motoria records it, the service stays.
                charge.requireRefund("Reembolsado en OmniaBrain", now);
                charge.markRefunded(now);
            }
            case REFUND_PENDING -> charge.markRefunded(now);
            case REFUNDED -> {
                // the credit note may arrive after the refund was accepted
            }
            default -> throw new IllegalStateException("A charge in status " + charge.getStatus()
                    + " cannot be refunded");
        }
        charge.attachCreditNote(event.invoiceKey(), event.documentUrl());
        Log.infov("payment.charge.refund_confirmed charge={0}", charge.getId());
        return ChargeStatus.REFUNDED.name();
    }

    private static PaymentGateway.GatewayEvent gatewayEvent(Charge charge, ChargeEvent event,
                                                            PaymentGateway.EventType type) {
        return new PaymentGateway.GatewayEvent(event.eventId(), type, charge.getId(),
                event.externalChargeId() == null ? charge.getProviderRef() : event.externalChargeId(),
                event.amount() == null ? charge.getAmount() : event.amount(),
                event.currency() == null ? charge.getCurrency() : event.currency());
    }
}
