package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.CarService;
import ai.motoria.carservice.domain.MaintenancePriceSummary;
import ai.motoria.carservice.domain.ServiceCategory;
import ai.motoria.carservice.domain.VehicleSize;
import ai.motoria.carservice.repository.CarServiceRepository;
import ai.motoria.common.port.MaintenancePricePort;
import ai.motoria.common.port.PartnerAgendaPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Implementation of {@link MaintenancePricePort} (add-costo-de-uso): the ACTIVE maintenance services of the ACTIVE
 * workshops, at the price of the vehicle size. Prices of «Servicios para su carro» are in colones.
 */
@ApplicationScoped
public class MaintenancePricePortAdapter implements MaintenancePricePort {

    static final String CURRENCY = "CRC";

    @Inject
    CarServiceRepository services;

    @Inject
    ServiceDirectory directory;

    /** Workshops a kind needs to be shown. Below it the figure would be the price of one business, not a reference. */
    @ConfigProperty(name = "motoria.running-costs.maintenance.min-workshops", defaultValue = "3")
    int minWorkshops;

    @Override
    @Transactional
    public Summary summarize(String bodyType, Integer seats) {
        int minimum = Math.max(1, minWorkshops);
        VehicleSize size = VehicleSize.fromBody(bodyType, seats);
        if (size == null) {
            return new Summary(null, minimum, List.of(), 0);
        }
        List<CarService> active = services.active(ServiceCategory.MAINTENANCE);
        Map<UUID, PartnerAgendaPort.PartnerCard> partners = directory.partners(active.stream()
                .map(CarService::getPartnerId).distinct().toList());
        List<MaintenancePriceSummary.Offer> offers = new ArrayList<>();
        for (CarService service : active) {
            PartnerAgendaPort.PartnerCard partner = partners.get(service.getPartnerId());
            if (partner == null || !partner.active() || service.getMaintenanceKind() == null) {
                continue;
            }
            service.priceFor(size).ifPresent(price -> offers.add(new MaintenancePriceSummary.Offer(
                    service.getPartnerId(), service.getMaintenanceKind(), price)));
        }
        MaintenancePriceSummary.Result result = MaintenancePriceSummary.summarize(offers, minimum);
        return new Summary(size.name(), minimum, result.lines().stream()
                .map(line -> new ServicePrice(line.kind().name(), line.min(), line.median(), line.max(),
                        line.workshops(), CURRENCY)).toList(), result.withheld());
    }
}
