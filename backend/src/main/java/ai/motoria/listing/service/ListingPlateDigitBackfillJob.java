package ai.motoria.listing.service;

import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.PlateDigit;
import ai.motoria.listing.repository.ListingRepository;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.List;
import java.util.UUID;

/**
 * Backfill of the plate digit (add-busqueda-dinamica, design D6). The plate lives in the vehicle schema and V13 does
 * not join schemas, so V13 leaves {@code plate_last_digit} null; this job fills it for the active listings through the
 * {@link VehicleRegistryPort}, page by page by id (one short transaction per page). New and updated listings get the
 * digit when they are saved, so after the first run the job only finds listings whose plate does not end in a digit.
 * It writes with a bulk update, without touching the audit columns (derived data, not an edit of the seller).
 */
@ApplicationScoped
public class ListingPlateDigitBackfillJob {

    @Inject
    ListingRepository listingRepository;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @ConfigProperty(name = "motoria.listing.plate-digit-backfill.enabled", defaultValue = "true")
    boolean enabled;

    @ConfigProperty(name = "motoria.listing.plate-digit-backfill.batch-size", defaultValue = "200")
    int batchSize;

    @Scheduled(every = "{motoria.listing.plate-digit-backfill.every:24h}",
            delayed = "{motoria.listing.plate-digit-backfill.delay:2m}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void backfill() {
        if (!enabled) {
            return;
        }
        int filled = run();
        if (filled > 0) {
            Log.infov("Plate digit backfill | filled={0}", filled);
        }
    }

    /**
     * @return how many listings got their plate digit in this run
     */
    int run() {
        int filled = 0;
        UUID afterId = null;
        while (true) {
            UUID cursor = afterId;
            PageResult result = QuarkusTransaction.requiringNew().call(() -> fillPage(cursor));
            filled += result.filled();
            if (result.lastId() == null) {
                return filled;
            }
            afterId = result.lastId();
        }
    }

    PageResult fillPage(UUID afterId) {
        List<Listing> page = listingRepository.listWithoutPlateDigit(afterId, Math.max(batchSize, 1));
        int filled = 0;
        for (Listing listing : page) {
            Integer digit = vehicleRegistryPort.findVehicle(listing.getVehicleId())
                    .map(VehicleSnapshot::plate)
                    .map(PlateDigit::lastDigit)
                    .orElse(null);
            if (digit != null) {
                filled += listingRepository.updatePlateDigit(listing.getId(), digit);
            }
        }
        return new PageResult(page.isEmpty() ? null : page.get(page.size() - 1).getId(), filled);
    }

    record PageResult(UUID lastId, int filled) {
    }
}
