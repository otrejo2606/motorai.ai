package ai.motoria.notary.service;

import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

/**
 * Chooses the digital signature adapter: only when {@code motoria.notary.digital-signature.enabled=true}, and then only
 * the fake one exists. Production stays {@link DigitalSignaturePort.Disabled}.
 */
@ApplicationScoped
public class DigitalSignatureProducer {

    @Produces
    @ApplicationScoped
    DigitalSignaturePort digitalSignaturePort(NotaryCaseSettings settings) {
        if (settings.digitalSignatureEnabled() && "fake".equals(settings.digitalSignatureProvider())) {
            Log.warn("notary.digital-signature: FAKE adapter enabled (tests and demos only)");
            return new DigitalSignaturePort.Fake();
        }
        return new DigitalSignaturePort.Disabled();
    }
}
