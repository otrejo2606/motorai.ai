package ai.motoria.payment.service;

import ai.motoria.payment.integration.OmniaBrainPaymentGateway;
import ai.motoria.payment.integration.PaymentGateway;
import io.quarkus.runtime.LaunchMode;
import io.quarkus.runtime.StartupEvent;
import io.quarkus.runtime.configuration.ConfigUtils;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

import java.util.List;
import java.util.Optional;
import org.jboss.logging.Logger;

/**
 * The configured provider among the available adapters. At startup it refuses an unknown provider and the sandbox in
 * production (ISO 27001 A.8.31, separation of environments). The only exception is the local demo, which runs the
 * production build with the explicit "demo" profile (deploy/demo) and logs a warning.
 */
@ApplicationScoped
public class PaymentGateways {

    static final String DEMO_PROFILE = "demo";
    private static final Logger LOG = Logger.getLogger(PaymentGateways.class);

    @Inject
    Instance<PaymentGateway> gateways;

    @Inject
    PaymentSettings settings;

    void check(@Observes StartupEvent event) {
        validate(LaunchMode.current(), ConfigUtils.getProfiles());
    }

    void validate(LaunchMode mode, List<String> profiles) {
        String provider = settings.provider();
        if (PaymentSettings.NONE.equals(provider)) {
            return;
        }
        if (find(provider).isEmpty()) {
            throw new IllegalStateException("Unknown payment provider: " + provider);
        }
        if (OmniaBrainPaymentGateway.NAME.equals(provider)
                && !find(provider).map(gateway -> gateway instanceof OmniaBrainPaymentGateway omnia && omnia.enabled()).orElse(false)) {
            throw new IllegalStateException("The omniabrain payment provider needs motoria.omniabrain.enabled=true");
        }
        find(provider).ifPresent(PaymentGateway::checkConfiguration);
        if ("sandbox".equals(provider) && mode == LaunchMode.NORMAL) {
            if (!profiles.contains(DEMO_PROFILE)) {
                throw new IllegalStateException("The sandbox payment provider is not allowed in production");
            }
            LOG.warn("Sandbox payments are enabled by the demo profile: no real money moves. Never use it in production.");
        }
    }

    public Optional<PaymentGateway> active() {
        String provider = settings.provider();
        return PaymentSettings.NONE.equals(provider) ? Optional.empty() : find(provider);
    }

    /** Names of the providers that can be asked for the result of a pending charge (reconciliation job). */
    public List<String> reconcilable() {
        List<String> names = new java.util.ArrayList<>();
        for (PaymentGateway gateway : gateways) {
            if (gateway.reconcilable()) {
                names.add(gateway.name());
            }
        }
        return names;
    }

    public Optional<PaymentGateway> find(String name) {
        for (PaymentGateway gateway : gateways) {
            if (gateway.name().equalsIgnoreCase(name)) {
                return Optional.of(gateway);
            }
        }
        return Optional.empty();
    }
}
