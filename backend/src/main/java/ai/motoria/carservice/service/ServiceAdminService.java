package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.CarService;
import ai.motoria.carservice.domain.ServiceSettings;
import ai.motoria.carservice.dto.ServiceRequests;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.exception.CarServiceErrorCodes;
import ai.motoria.carservice.repository.CarServiceRepository;
import ai.motoria.carservice.repository.ServiceSettingsRepository;
import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Backoffice of «Servicios para su carro» (add-servicios-carro, design D6): every service (to build mixed packs and to
 * pause one), and the parameters (commissions, quote deadline and reach, seller discount, informative tint text) that
 * only an ADMIN changes.
 */
@ApplicationScoped
public class ServiceAdminService {

    @Inject
    CarServiceRepository services;

    @Inject
    ServiceSettingsRepository settingsRepository;

    @Inject
    ServiceDirectory directory;

    @Transactional
    public List<ServiceViews.ServiceCard> services() {
        return directory.cards(services.all(), new ServiceDirectory.Context(null, null, false, null, true));
    }

    @Transactional
    @Audited
    public ServiceViews.ServiceCard setActive(UUID id, boolean active) {
        CarService service = services.findById(id);
        if (service == null) {
            throw new NotFoundException(CarServiceErrorCodes.SERVICES_NOT_FOUND, "Service not found");
        }
        if (active) {
            service.activate();
        } else {
            service.pause();
        }
        return directory.card(service, ServiceDirectory.Context.of(null));
    }

    @Transactional
    public ServiceViews.Settings settings() {
        return view(settingsRepository.current());
    }

    @Transactional
    @Audited
    public ServiceViews.Settings updateSettings(ServiceRequests.SaveSettings request) {
        ServiceSettings settings = settingsRepository.findById(ServiceSettings.ID);
        if (settings == null) {
            throw new NotFoundException(CarServiceErrorCodes.SERVICES_NOT_FOUND, "Settings not found");
        }
        try {
            settings.update(new ServiceSettings.Data(request.commissionPct(), request.defaultCommissionPct(),
                    request.quoteResponseHours(), request.quoteRadiusKm(), request.quoteMaxPartners(),
                    request.sellerDiscountPct(), request.tintInfoText(), request.tintInfoSource()));
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(CarServiceErrorCodes.SERVICES_SETTINGS_INVALID, exception.getMessage(),
                    List.of(exception.getMessage()));
        }
        return view(settings);
    }

    static ServiceViews.Settings view(ServiceSettings settings) {
        return new ServiceViews.Settings(settings.getCommissionPct(), settings.getDefaultCommissionPct(),
                settings.getQuoteResponseHours(), settings.getQuoteRadiusKm(), settings.getQuoteMaxPartners(),
                settings.getSellerDiscountPct(), settings.getTintInfoText(), settings.getTintInfoSource());
    }
}
