package ai.motoria.notary.service;

import io.quarkus.logging.Log;
import io.quarkus.runtime.LaunchMode;
import io.quarkus.runtime.StartupEvent;
import io.quarkus.runtime.configuration.ConfigUtils;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Produces;

import java.util.List;

/**
 * Chooses the digital signature adapter: only when {@code motoria.notary.digital-signature.enabled=true}, and then only
 * the fake one exists. Production stays {@link DigitalSignaturePort.Disabled}. Like the other simulators (sandbox
 * payments, insurance quote simulator), the fake adapter is refused in a production build ({@link LaunchMode#NORMAL})
 * unless the "demo" profile is active: the backend does not start.
 */
@ApplicationScoped
public class DigitalSignatureProducer {

    static final String DEMO_PROFILE = "demo";

    void check(@Observes StartupEvent event, NotaryCaseSettings settings) {
        select(settings.digitalSignatureEnabled(), settings.digitalSignatureProvider(), LaunchMode.current(),
                ConfigUtils.getProfiles());
    }

    @Produces
    @ApplicationScoped
    DigitalSignaturePort digitalSignaturePort(NotaryCaseSettings settings) {
        return select(settings.digitalSignatureEnabled(), settings.digitalSignatureProvider(), LaunchMode.current(),
                ConfigUtils.getProfiles());
    }

    static DigitalSignaturePort select(boolean enabled, String provider, LaunchMode mode, List<String> profiles) {
        if (enabled && "fake".equals(provider)) {
            if (mode == LaunchMode.NORMAL && !profiles.contains(DEMO_PROFILE)) {
                throw new IllegalStateException("The fake digital signature adapter is not allowed in production");
            }
            Log.warn("notary.digital-signature: FAKE adapter enabled (tests and demos only)");
            return new DigitalSignaturePort.Fake();
        }
        return new DigitalSignaturePort.Disabled();
    }
}
