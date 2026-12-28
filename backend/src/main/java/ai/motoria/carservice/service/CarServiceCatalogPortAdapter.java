package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.CarService;
import ai.motoria.carservice.repository.CarServiceRepository;
import ai.motoria.common.port.CarServiceCatalogPort;
import ai.motoria.common.port.PartnerAgendaPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Implementation of {@link CarServiceCatalogPort} (add-servicios-carro): «title · partner» of each service.
 */
@ApplicationScoped
public class CarServiceCatalogPortAdapter implements CarServiceCatalogPort {

    @Inject
    CarServiceRepository services;

    @Inject
    ServiceDirectory directory;

    @Override
    @Transactional
    public Map<UUID, String> describe(Collection<UUID> serviceIds) {
        if (serviceIds == null || serviceIds.isEmpty()) {
            return Map.of();
        }
        List<CarService> found = services.byIds(serviceIds);
        Map<UUID, PartnerAgendaPort.PartnerCard> partners = directory.partners(found.stream()
                .map(CarService::getPartnerId).distinct().toList());
        Map<UUID, String> names = new LinkedHashMap<>();
        for (CarService service : found) {
            PartnerAgendaPort.PartnerCard partner = partners.get(service.getPartnerId());
            names.put(service.getId(), service.getTitle() + (partner == null ? "" : " · " + partner.name()));
        }
        return names;
    }
}
