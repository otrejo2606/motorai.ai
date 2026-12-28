package ai.motoria.payment.service;

import ai.motoria.common.exception.DependencyUnavailableException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.payment.domain.Charge;
import ai.motoria.payment.domain.ChargeStatus;
import ai.motoria.payment.dto.CheckoutFormResponse;
import ai.motoria.payment.exception.PaymentErrorCodes;
import ai.motoria.payment.integration.PaymentGateway;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Form-POST checkouts (add-pagos-cybersource D2). The signed fields are built for each attempt (fresh transaction id
 * and signature time), only for the payer of a pending charge and only by its own provider; any module that charges
 * through {@code ChargePort} gets it without changes.
 */
@ApplicationScoped
public class HostedCheckoutService {

    @Inject
    PaymentQueryService queries;

    @Inject
    PaymentGateways gateways;

    @Inject
    PaymentSettings settings;

    public CheckoutFormResponse form(UUID chargeId, String language) {
        Charge charge = queries.own(chargeId);
        Instant now = Instant.now();
        if (charge.getStatus() != ChargeStatus.PENDING || charge.isExpired(now)) {
            throw new InvalidStateException(PaymentErrorCodes.PAYMENT_CHARGE_INVALID_STATE, "The charge is not pending");
        }
        // A form issued in the last minutes would be paid on the provider's page after the charge expired (the service
        // was already released) and the money would have to go back. The payer starts a new request instead.
        if (charge.getExpiresAt().isBefore(now.plus(settings.checkoutFormMinRemaining()))) {
            throw new InvalidStateException(PaymentErrorCodes.PAYMENT_CHARGE_INVALID_STATE,
                    "The charge is about to expire");
        }
        PaymentGateway gateway = gateways.find(charge.getProvider()).filter(PaymentGateway::usesHostedForm)
                .orElseThrow(() -> new InvalidStateException(PaymentErrorCodes.PAYMENT_CHARGE_INVALID_STATE,
                        "The charge has no form checkout"));
        Optional<PaymentGateway.HostedForm> form;
        try {
            form = gateway.hostedForm(new PaymentGateway.HostedFormRequest(charge.getId(), charge.getAmount(),
                    charge.getCurrency(), charge.getProviderRef(), "en".equals(language) ? "en" : "es"));
        } catch (RuntimeException exception) {
            Log.warnv("payment.checkout_form.error charge={0} error={1}", chargeId, exception.getClass().getSimpleName());
            throw new DependencyUnavailableException(PaymentErrorCodes.PAYMENT_PROVIDER_UNAVAILABLE,
                    "The payment provider is not available", exception);
        }
        PaymentGateway.HostedForm built = form.orElseThrow(() -> new DependencyUnavailableException(
                PaymentErrorCodes.PAYMENT_PROVIDER_UNAVAILABLE, "The payment provider is not available"));
        return new CheckoutFormResponse(built.action(), "POST", built.fields());
    }
}
