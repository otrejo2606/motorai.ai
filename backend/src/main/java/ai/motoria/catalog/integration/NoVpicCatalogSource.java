package ai.motoria.catalog.integration;

import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

/**
 * Default and only adapter of {@link VpicCatalogSourcePort} until the owner enables the update (gate 0.3). Never calls
 * out and returns no models.
 */
@ApplicationScoped
public class NoVpicCatalogSource implements VpicCatalogSourcePort {

    public static final String SOURCE = "none";

    @Override
    public List<VpicModel> modelsOf(String makeCode, String makeSourceRef) {
        return List.of();
    }

    @Override
    public String sourceName() {
        return SOURCE;
    }
}
