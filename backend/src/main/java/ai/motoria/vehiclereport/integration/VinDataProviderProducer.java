package ai.motoria.vehiclereport.integration;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Chooses the {@link VinDataProvider} from motoria.vehicle-report.vin.provider ("nhtsa" or "demo"). Any other value
 * falls back to the demo adapter, which never calls out.
 */
@ApplicationScoped
public class VinDataProviderProducer {

    @Produces
    @ApplicationScoped
    VinDataProvider vinDataProvider(
            @ConfigProperty(name = "motoria.vehicle-report.vin.provider", defaultValue = "nhtsa") String provider,
            NhtsaVinAdapter nhtsaAdapter,
            DemoVinAdapter demoAdapter) {
        return NhtsaVinAdapter.PROVIDER.equalsIgnoreCase(provider.trim()) ? nhtsaAdapter : demoAdapter;
    }
}
