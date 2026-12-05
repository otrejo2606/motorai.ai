package ai.motoria.ai.integration;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Chooses the {@link InspectionVisionModelPort} adapter from motoria.ai.inspection-vision.provider. Only "http"
 * selects Motoria's inference service; any other value falls back to the stub, which never calls out.
 */
@ApplicationScoped
public class InspectionVisionModelPortProducer {

    @Produces
    @ApplicationScoped
    InspectionVisionModelPort inspectionVisionModelPort(
            @ConfigProperty(name = "motoria.ai.inspection-vision.provider", defaultValue = "stub") String provider,
            HttpInspectionVisionModelAdapter httpAdapter,
            StubInspectionVisionModelAdapter stubAdapter) {
        return HttpInspectionVisionModelAdapter.PROVIDER.equalsIgnoreCase(provider.trim()) ? httpAdapter : stubAdapter;
    }
}
