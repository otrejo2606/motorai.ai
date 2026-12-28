package ai.motoria.ai.integration;

import ai.motoria.ai.service.ReferencePoint;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

/**
 * Default and only adapter of {@link ExternalPriceSourcePort} until the owner signs a source with permission of use
 * (gate 3.1). Never calls out and returns no prices.
 */
@ApplicationScoped
public class NoExternalPriceSource implements ExternalPriceSourcePort {

    public static final String SOURCE = "none";

    @Override
    public List<ReferencePoint> lookup(String countryCode, String brand, String model, int yearFrom, int yearTo,
                                       String currency) {
        return List.of();
    }

    @Override
    public String sourceName() {
        return SOURCE;
    }
}
