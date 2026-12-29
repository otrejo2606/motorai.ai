package ai.motoria.payment.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.payment.integration.OmniaBrainPaymentGateway;
import ai.motoria.payment.integration.PaymentGateway;
import ai.motoria.payment.integration.facturero.FactureroPaymentGateway;
import io.quarkus.runtime.LaunchMode;
import io.quarkus.runtime.StartupEvent;
import io.quarkus.runtime.configuration.ConfigUtils;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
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

    /** Result of the configuration check of the providers that are not the active one (it does not change at runtime). */
    private final Map<String, Boolean> configured = new ConcurrentHashMap<>();

    void check(@Observes StartupEvent event) {
        validate(LaunchMode.current(), ConfigUtils.getProfiles());
    }

    void validate(LaunchMode mode, List<String> profiles) {
        for (PaymentGateway gateway : gateways) {
            if (gateway.dedicated()) {
                gateway.checkConfiguration();
            }
        }
        String provider = settings.provider();
        if (FactureroPaymentGateway.NAME.equals(provider)) {
            throw new IllegalStateException("Facturero is not a general payment provider: use motoria.facturero.purposes");
        }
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

    /** The provider of new charges of a purpose: the one that reserves it by configuration, or the active one. */
    public Optional<PaymentGateway> forPurpose(ChargePurpose purpose) {
        for (PaymentGateway gateway : gateways) {
            if (gateway.takes(purpose)) {
                return Optional.of(gateway);
            }
        }
        return active();
    }

    /**
     * The gateway that takes the notifications (and browser returns) addressed to a provider name: the active one, or
     * another real provider that is still fully configured. Charges opened before the active provider changed keep
     * notifying their own provider, and their payments must be applied (or refunded) all the same.
     * <p>
     * Trust still comes only from the signature the gateway verifies. A provider that is not the active one is taken
     * only if it is not a simulator (the sandbox is never reachable this way) and its configuration check passes, so a
     * gateway without its secrets can never be asked to verify anything.
     */
    public Optional<PaymentGateway> forNotifications(String name) {
        Optional<PaymentGateway> active = active().filter(gateway -> gateway.name().equalsIgnoreCase(name));
        if (active.isPresent()) {
            return active;
        }
        return find(name).filter(gateway -> !gateway.simulated()).filter(this::configured);
    }

    private boolean configured(PaymentGateway gateway) {
        return configured.computeIfAbsent(gateway.name(), key -> {
            try {
                gateway.checkConfiguration();
                return true;
            } catch (RuntimeException exception) {
                return false;
            }
        });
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
