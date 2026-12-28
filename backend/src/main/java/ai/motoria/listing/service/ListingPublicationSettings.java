package ai.motoria.listing.service;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Optional;

/**
 * Paid publication and registry check (add-publicacion-pagada). Without a fee publishing is free and the registry
 * check runs as soon as the listing goes to review.
 */
@ApplicationScoped
public class ListingPublicationSettings {

    @ConfigProperty(name = "motoria.publication.fee")
    Optional<BigDecimal> fee;

    @ConfigProperty(name = "motoria.publication.currency", defaultValue = "CRC")
    String currency;

    @ConfigProperty(name = "motoria.listing.registry-check.batch", defaultValue = "20")
    int batch;

    @ConfigProperty(name = "motoria.listing.registry-check.max-attempts", defaultValue = "5")
    int maxAttempts;

    @ConfigProperty(name = "motoria.listing.registry-check.retry-after", defaultValue = "PT15M")
    Duration retryAfter;

    /** The publication fee, absent when publishing is free. */
    public Optional<BigDecimal> fee() {
        return fee.filter(value -> value.signum() > 0);
    }

    public String currency() {
        return currency;
    }

    public int batch() {
        return Math.max(1, batch);
    }

    public int maxAttempts() {
        return Math.max(1, maxAttempts);
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}
