package ai.motoria.listing.service;

import ai.motoria.listing.domain.TrustSealPolicy;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;

/**
 * Validity of each review of the «Motoria Trust Verified» seal (add-sello-trust-verified, design D2). A change applies
 * to every listing at the next refresh of its evidence.
 */
@ApplicationScoped
public class TrustSealSettings {

    @ConfigProperty(name = "motoria.trust-seal.registry-validity", defaultValue = "P7D")
    Duration registryValidity;

    @ConfigProperty(name = "motoria.trust-seal.ai-validity", defaultValue = "P30D")
    Duration aiValidity;

    @ConfigProperty(name = "motoria.trust-seal.mechanical-validity", defaultValue = "P30D")
    Duration mechanicalValidity;

    @ConfigProperty(name = "motoria.trust-seal.job.batch", defaultValue = "200")
    int batch;

    public TrustSealPolicy.Durations durations() {
        return new TrustSealPolicy.Durations(registryValidity, aiValidity, mechanicalValidity);
    }

    public int batch() {
        return Math.max(1, batch);
    }
}
