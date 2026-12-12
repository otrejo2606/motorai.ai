package ai.motoria.payment.service;

import ai.motoria.payment.integration.PaymentGateway;
import io.quarkus.runtime.LaunchMode;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

import java.util.Optional;

/**
 * The configured provider among the available adapters. At startup it refuses an unknown provider and the sandbox in
 * production (ISO 27001 A.8.31, separation of environments).
 */
@ApplicationScoped
public class PaymentGateways {

    @Inject
    Instance<PaymentGateway> gateways;

    @Inject
    PaymentSettings settings;

    void check(@Observes StartupEvent event) {
        validate(LaunchMode.current());
    }

    void validate(LaunchMode mode) {
        String provider = settings.provider();
        if (PaymentSettings.NONE.equals(provider)) {
            return;
        }
        if (find(provider).isEmpty()) {
            throw new IllegalStateException("Unknown payment provider: " + provider);
        }
        if ("sandbox".equals(provider) && mode == LaunchMode.NORMAL) {
            throw new IllegalStateException("The sandbox payment provider is not allowed in production");
        }
    }

    public Optional<PaymentGateway> active() {
        String provider = settings.provider();
        return PaymentSettings.NONE.equals(provider) ? Optional.empty() : find(provider);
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
