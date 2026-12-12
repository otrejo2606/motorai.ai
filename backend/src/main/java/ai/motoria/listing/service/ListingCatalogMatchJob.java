package ai.motoria.listing.service;

import ai.motoria.common.port.CatalogMatch;
import ai.motoria.common.port.CatalogPort;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.repository.ListingRepository;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Matching of the listings without a catalog model (add-catalogo-vehiculos, design D4): the listings created before V41
 * and those whose names were pending, which match once an ADMIN approves or maps the name. Page by page by id, one
 * short transaction per page, through the {@link CatalogPort}. It writes with a bulk update, without touching the
 * audit columns (derived data, not an edit of the seller). A listing whose names stay pending only adds its usage to
 * the inbox once (the usage row is unique).
 */
@ApplicationScoped
public class ListingCatalogMatchJob {

    @Inject
    ListingRepository listingRepository;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    CatalogPort catalogPort;

    @ConfigProperty(name = "motoria.listing.catalog-match.enabled", defaultValue = "true")
    boolean enabled;

    @ConfigProperty(name = "motoria.listing.catalog-match.batch-size", defaultValue = "200")
    int batchSize;

    @Scheduled(every = "{motoria.listing.catalog-match.every:6h}",
            delayed = "{motoria.listing.catalog-match.delay:3m}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void match() {
        if (!enabled) {
            return;
        }
        int matched = run();
        if (matched > 0) {
            Log.infov("Catalog match of listings | updated={0}", matched);
        }
    }

    /**
     * @return how many listings changed their catalog codes in this run
     */
    int run() {
        int matched = 0;
        UUID afterId = null;
        while (true) {
            UUID cursor = afterId;
            PageResult result = QuarkusTransaction.requiringNew().call(() -> matchPage(cursor));
            matched += result.matched();
            if (result.lastId() == null) {
                return matched;
            }
            afterId = result.lastId();
        }
    }

    PageResult matchPage(UUID afterId) {
        List<Listing> page = listingRepository.listWithoutCatalog(afterId, Math.max(batchSize, 1));
        int matched = 0;
        for (Listing listing : page) {
            if (listing.getBrand() == null || listing.getBrand().isBlank()) {
                continue;
            }
            try {
                VehicleSnapshot vehicle = vehicleRegistryPort.findVehicle(listing.getVehicleId()).orElse(null);
                CatalogMatch match = ListingCatalogService.merge(listing,
                        catalogPort.match(ListingCatalogService.registryRequest(listing, vehicle)));
                if (changed(listing, match)) {
                    matched += listingRepository.updateCatalogCodes(listing.getId(), match.makeCode(),
                            match.modelCode(), match.versionCode());
                }
            } catch (RuntimeException exception) {
                Log.warnv("Catalog match of a listing skipped | listing={0} error={1}", listing.getId(),
                        exception.getClass().getSimpleName());
            }
        }
        return new PageResult(page.isEmpty() ? null : page.get(page.size() - 1).getId(), matched);
    }

    static boolean changed(Listing listing, CatalogMatch match) {
        return !Objects.equals(listing.getCatalogMakeCode(), match.makeCode())
                || !Objects.equals(listing.getCatalogModelCode(), match.modelCode())
                || !Objects.equals(listing.getCatalogVersionCode(), match.versionCode());
    }

    record PageResult(UUID lastId, int matched) {
    }
}
