package ai.motoria.omniabrain.service;

import ai.motoria.omniabrain.integration.HttpOmniaBrainTransport;
import ai.motoria.omniabrain.integration.ManualOmniaBrainTransport;
import ai.motoria.omniabrain.integration.OmniaBrainTransport;
import ai.motoria.omniabrain.integration.SimulatorOmniaBrainTransport;
import io.quarkus.logging.Log;
import io.quarkus.runtime.LaunchMode;
import io.quarkus.runtime.StartupEvent;
import io.quarkus.runtime.configuration.ConfigUtils;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

import java.util.List;

/**
 * The adapter chosen by {@code motoria.omniabrain.adapter}. At startup (only when the integration is enabled) it refuses
 * an unknown adapter, the http adapter without base URL or outbound secret, and the simulator in production unless the
 * explicit "demo" profile is active (ISO 27001 A.8.31, separation of environments).
 */
@ApplicationScoped
public class OmniaBrainTransports {

    static final String DEMO_PROFILE = "demo";

    @Inject
    OmniaBrainSettings settings;

    @Inject
    ManualOmniaBrainTransport manual;

    @Inject
    HttpOmniaBrainTransport http;

    @Inject
    SimulatorOmniaBrainTransport simulator;

    void check(@Observes StartupEvent event) {
        validate(LaunchMode.current(), ConfigUtils.getProfiles());
    }

    void validate(LaunchMode mode, List<String> profiles) {
        if (!settings.enabled()) {
            return;
        }
        String adapter = settings.adapter();
        switch (adapter) {
            case OmniaBrainSettings.MANUAL -> Log.info("omniabrain.adapter manual: events stay for manual loading");
            case OmniaBrainSettings.HTTP -> {
                if (settings.httpBaseUrl().isEmpty() || settings.outboundSecret().isEmpty()
                        || settings.webhookSecret().isEmpty()) {
                    throw new IllegalStateException("The omniabrain http adapter needs base URL, outbound secret and"
                            + " webhook secret");
                }
            }
            case OmniaBrainSettings.SIMULATOR -> {
                if (mode == LaunchMode.NORMAL) {
                    if (!profiles.contains(DEMO_PROFILE)) {
                        throw new IllegalStateException("The omniabrain simulator is not allowed in production");
                    }
                    Log.warn("OmniaBrain simulator enabled by the demo profile: invoices are fake (DEMO). Never use it"
                            + " in production.");
                }
            }
            default -> throw new IllegalStateException("Unknown omniabrain adapter: " + adapter);
        }
    }

    public OmniaBrainTransport active() {
        return switch (settings.adapter()) {
            case OmniaBrainSettings.HTTP -> http;
            case OmniaBrainSettings.SIMULATOR -> simulator;
            default -> manual;
        };
    }
}
