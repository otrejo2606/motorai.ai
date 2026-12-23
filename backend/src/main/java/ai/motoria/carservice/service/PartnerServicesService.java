package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.CarService;
import ai.motoria.carservice.domain.ServiceCategory;
import ai.motoria.carservice.dto.ServiceRequests;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.exception.CarServiceErrorCodes;
import ai.motoria.carservice.repository.CarServiceRepository;
import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.PartnerAgendaPort;
import ai.motoria.common.security.CurrentUser;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * The partner's panel of services (add-servicios-carro, design D1): an active operator of an ACTIVE partner (approved
 * by the backoffice) publishes, edits and pauses the services of the categories its kind allows. Another partner's
 * service is «not found».
 */
@ApplicationScoped
public class PartnerServicesService {

    @Inject
    CarServiceRepository services;

    @Inject
    PartnerAgendaPort agenda;

    @Inject
    ServiceDirectory directory;

    @Inject
    CurrentUser currentUser;

    @Transactional
    public ServiceViews.PartnerCatalog catalog() {
        List<UUID> partnerIds = agenda.partnersOfOperator(currentUser.id());
        if (partnerIds.isEmpty()) {
            throw new ForbiddenOperationException(CarServiceErrorCodes.SERVICES_PARTNER_NOT_ALLOWED,
                    "The user is not an active operator of any partner");
        }
        List<ServiceViews.PartnerSummary> partners = agenda.findAll(partnerIds).stream()
                .map(partner -> new ServiceViews.PartnerSummary(partner.id(), partner.name(), partner.kind(),
                        partner.active(), ServiceCategory.allowedFor(partner.kind()).stream()
                                .sorted().map(Enum::name).toList()))
                .toList();
        List<ServiceViews.ServiceCard> cards = directory.cards(services.ofPartners(partnerIds),
                new ServiceDirectory.Context(null, null, false, null, true));
        return new ServiceViews.PartnerCatalog(partners, cards);
    }

    @Transactional
    @Audited
    public ServiceViews.ServiceCard create(ServiceRequests.SaveService request) {
        if (request.partnerId() == null) {
            throw invalid("partnerId");
        }
        PartnerAgendaPort.PartnerCard partner = operatorPartner(request.partnerId());
        if (!partner.active()) {
            throw new BusinessRuleException(CarServiceErrorCodes.SERVICES_PARTNER_NOT_ACTIVE,
                    "The partner must be approved before publishing services");
        }
        requireAllowed(partner, request.category());
        CarService service;
        try {
            service = CarService.create(partner.id(), data(request));
        } catch (IllegalArgumentException exception) {
            throw invalid(exception.getMessage());
        }
        services.persist(service);
        return directory.card(service, ServiceDirectory.Context.of(null));
    }

    @Transactional
    @Audited
    public ServiceViews.ServiceCard update(UUID id, ServiceRequests.SaveService request) {
        CarService service = operatorService(id);
        try {
            service.update(data(request));
        } catch (IllegalArgumentException exception) {
            throw invalid(exception.getMessage());
        }
        return directory.card(service, ServiceDirectory.Context.of(null));
    }

    @Transactional
    @Audited
    public ServiceViews.ServiceCard setActive(UUID id, boolean active) {
        CarService service = operatorService(id);
        if (active) {
            PartnerAgendaPort.PartnerCard partner = operatorPartner(service.getPartnerId());
            if (!partner.active()) {
                throw new BusinessRuleException(CarServiceErrorCodes.SERVICES_PARTNER_NOT_ACTIVE,
                        "The partner must be approved before publishing services");
            }
            service.activate();
        } else {
            service.pause();
        }
        return directory.card(service, ServiceDirectory.Context.of(null));
    }

    private CarService operatorService(UUID id) {
        CarService service = services.findById(id);
        if (service == null || !agenda.partnersOfOperator(currentUser.id()).contains(service.getPartnerId())) {
            throw new NotFoundException(CarServiceErrorCodes.SERVICES_NOT_FOUND, "Service not found");
        }
        return service;
    }

    private PartnerAgendaPort.PartnerCard operatorPartner(UUID partnerId) {
        if (!agenda.partnersOfOperator(currentUser.id()).contains(partnerId)) {
            throw new ForbiddenOperationException(CarServiceErrorCodes.SERVICES_PARTNER_NOT_ALLOWED,
                    "The user is not an active operator of this partner");
        }
        return agenda.find(partnerId).orElseThrow(() -> new NotFoundException(CarServiceErrorCodes.SERVICES_NOT_FOUND,
                "Partner not found"));
    }

    static void requireAllowed(PartnerAgendaPort.PartnerCard partner, ServiceCategory category) {
        if (!ServiceCategory.allowedFor(partner.kind()).contains(category)) {
            throw new BusinessRuleException(CarServiceErrorCodes.SERVICES_CATEGORY_NOT_ALLOWED,
                    "The partner kind does not allow this category");
        }
    }

    static CarService.Data data(ServiceRequests.SaveService request) {
        return new CarService.Data(request.category(), request.title(), request.summary(), request.includes(),
                request.warranty(), request.durationMinutes(), request.prices(), request.mobileAvailable(),
                request.mobileSurcharge(), request.colors() == null ? List.of() : request.colors().stream()
                        .map(color -> new CarService.Color(color.hex(), color.name())).toList(),
                request.finishes(), request.installCategories(), request.sortOrder(), request.maintenanceKind());
    }

    private static InvalidRequestException invalid(String field) {
        return new InvalidRequestException(CarServiceErrorCodes.SERVICES_INVALID, field, List.of(field));
    }
}
