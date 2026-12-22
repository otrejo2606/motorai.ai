package ai.motoria.vehiclereport.integration;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * History of a vehicle in the United States (salvage or rebuilt title, total loss, auctions, odometer brands), for
 * imported vehicles (add-informe-vehiculo, design D5). There is NO free public service for it: the title data belongs
 * to NMVTIS and is only sold by approved providers. Motoria has not contracted any, so there is NO implementation of
 * this port: the report shows the section as NO_CONSULTADO. A future adapter (a bean implementing this interface) turns
 * the section on without touching the report.
 */
public interface UsHistoryProvider {

    /** Name of the contracted provider, shown as the source. */
    String name();

    /** @param vin a VIN that passed {@code VinValidator}; empty when the provider has nothing for it */
    Optional<UsHistory> lookup(String vin);

    /**
     * @param brands title brands as the provider names them (SALVAGE, REBUILT, FLOOD...)
     */
    record UsHistory(List<String> brands, String summary, Instant checkedAt) {
    }
}
