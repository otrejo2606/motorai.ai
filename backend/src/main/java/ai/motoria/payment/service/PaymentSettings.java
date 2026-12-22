package ai.motoria.payment.service;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;

/**
 * Payment configuration (add-cobros-motoria). {@code motoria.payment.provider} is "none" until the owner contracts a
 * provider (gate 0.2); with "none", services that have a configured fee cannot be requested, so Motoria never delivers
 * a paid service without charging it.
 */
@ApplicationScoped
public class PaymentSettings {

    public static final String NONE = "none";

    @ConfigProperty(name = "motoria.payment.provider", defaultValue = NONE)
    String provider;

    @ConfigProperty(name = "motoria.payment.checkout-ttl", defaultValue = "PT30M")
    Duration checkoutTtl;

    @ConfigProperty(name = "motoria.payment.checkout-base-url", defaultValue = "http://localhost:5173")
    String checkoutBaseUrl;

    /**
     * Time a pending charge must still have before a new hosted form is issued (audit #10). The payer needs a few
     * minutes on the provider's page; a form issued in the last moments would be paid after the charge expired and
     * the money would have to be refunded. Never more than half the checkout time.
     */
    @ConfigProperty(name = "motoria.payment.checkout-form-min-remaining", defaultValue = "PT5M")
    Duration checkoutFormMinRemaining;

    public Duration checkoutFormMinRemaining() {
        Duration half = checkoutTtl == null ? null : checkoutTtl.dividedBy(2);
        if (checkoutFormMinRemaining == null || checkoutFormMinRemaining.isNegative()) {
            return Duration.ZERO;
        }
        return half != null && half.compareTo(checkoutFormMinRemaining) < 0 ? half : checkoutFormMinRemaining;
    }

    public String provider() {
        return provider == null || provider.isBlank() ? NONE : provider.trim().toLowerCase();
    }

    public Duration checkoutTtl() {
        return checkoutTtl;
    }

    /** A page of the portal (for example "/mis-pagos"). */
    public String portalUrl(String path) {
        return checkoutBaseUrl.replaceAll("/+$", "") + path;
    }

    /** Where the provider sends the payer back: the charge page of the portal. */
    public String returnUrl(java.util.UUID chargeId) {
        return checkoutBaseUrl.replaceAll("/+$", "") + "/payments/" + chargeId;
    }
}
