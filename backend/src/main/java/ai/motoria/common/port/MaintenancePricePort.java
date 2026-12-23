package ai.motoria.common.port;

import java.math.BigDecimal;
import java.util.List;

/**
 * Implemented by {@code carservice} (add-costo-de-uso): what the allied workshops of Motoria charge for each kind of
 * maintenance, for the size of a vehicle. The only source are the prices the workshops themselves publish in
 * «Servicios para su carro»; a kind with fewer workshops than the configured minimum is withheld, never estimated.
 */
public interface MaintenancePricePort {

    /**
     * @param bodyType body of the vehicle (code of the listing) or null
     * @param seats    seats when known
     */
    Summary summarize(String bodyType, Integer seats);

    /**
     * @param vehicleSize  size the prices are for (COMPACT, SEDAN, SUV, LARGE, VAN); null when the body has no size
     * @param minWorkshops minimum of workshops for a kind to be shown
     * @param services     kinds with enough workshops, in the order of the catalog of kinds
     * @param withheld     kinds that have some price but not enough workshops yet
     */
    record Summary(String vehicleSize, int minWorkshops, List<ServicePrice> services, int withheld) {

        public Summary {
            services = services == null ? List.of() : List.copyOf(services);
        }
    }

    /**
     * @param kind      kind of maintenance (OIL_CHANGE, BRAKE_PADS...)
     * @param workshops workshops behind the figures (one price per workshop: its lowest for that kind and size)
     */
    record ServicePrice(String kind, BigDecimal min, BigDecimal median, BigDecimal max, int workshops,
                        String currency) {
    }
}
