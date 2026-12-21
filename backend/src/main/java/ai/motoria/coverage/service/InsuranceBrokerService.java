package ai.motoria.coverage.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserContactSnapshot;
import ai.motoria.coverage.domain.CoverageEvent;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.Partner;
import ai.motoria.coverage.domain.PartnerRequest;
import ai.motoria.coverage.domain.RequestSource;
import ai.motoria.coverage.dto.CoverageRequests;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.exception.CoverageErrorCodes;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * «Solicitar contacto de …» (add-respaldo-aliados, design D13). Every insurance request goes through the configured
 * insurance broker: Motoria receives the request, names the broker and its license, asks for the authorization to share
 * the minimum data (name, phone and the car), records date, consent, origin and status, and lets the client continue the
 * purchase without insurance. The broker advises and places the policy with the insurer the client chooses; Motoria
 * issues nothing and, by default, records no income from insurance.
 * <p>
 * This is the public entry point other features call (for example «Mi Garaje» with origin {@code MI_GARAJE}).
 */
@ApplicationScoped
public class InsuranceBrokerService {

    static final String DATA_SHARED = "Nombre, teléfono y datos del carro";

    @Inject
    PartnerRequestService requestService;

    @Inject
    CoverageCatalogService catalog;

    @Inject
    CoverageSettings settings;

    @Inject
    VehicleResolver vehicles;

    @Inject
    UserContactPort userContactPort;

    @Inject
    CoverageTimeline timeline;

    @Transactional
    public CoverageViews.BrokerContactView requestContact(UUID clientId, CoverageRequests.BrokerContact request) {
        Partner broker = catalog.brokerPartner().orElseThrow(() -> new BusinessRuleException(
                CoverageErrorCodes.COVERAGE_BROKER_NOT_AVAILABLE, "The insurance broker is not available"));
        requestService.requireConsent(request.consentAccepted(), request.consentVersion());
        UserContactSnapshot contact = userContactPort.findContact(clientId)
                .filter(value -> present(value.fullName()) && present(value.phone()))
                .orElseThrow(() -> new BusinessRuleException(CoverageErrorCodes.COVERAGE_CONTACT_PHONE_REQUIRED,
                        "Add your name and phone to your profile so the broker can contact you"));
        Instant now = Instant.now();
        VehicleResolver.Resolved vehicle = resolve(clientId, request, now).orElseThrow(() -> new BusinessRuleException(
                CoverageErrorCodes.COVERAGE_VEHICLE_REQUIRED, "The car of the request was not found"));
        PartnerRequest created = requestService.open(clientId, CoverageProduct.INSURANCE, broker, vehicle,
                request.consentVersion(), RequestSource.BUYER, request.origin(), null, now);
        // Ley 8968: what is shared and with whom, when the client authorizes it.
        timeline.dataSent(CoverageEvent.Subject.REQUEST, created.getId(), settings.brokerName(), DATA_SHARED, now);
        CoverageViews.RequestView view = requestService.view(created);
        return new CoverageViews.BrokerContactView(view, settings.brokerName(), settings.brokerLicense().orElse(null));
    }

    private Optional<VehicleResolver.Resolved> resolve(UUID clientId, CoverageRequests.BrokerContact request,
                                                       Instant now) {
        return switch (request.origin()) {
            case LISTING -> request.listingId() == null ? Optional.empty()
                    : vehicles.fromListing(request.listingId(), now);
            case VERIFICATION_REPORT -> request.verificationOrderId() == null ? Optional.empty()
                    : vehicles.fromReport(request.verificationOrderId(), clientId, now);
            case SHARED_REPORT -> vehicles.fromSharedReport(request.reportToken(), now);
            case CERTIFICATION_REPORT -> request.inspectionId() == null ? Optional.empty()
                    : vehicles.fromCertificationReport(request.inspectionId(), now);
            case MI_GARAJE -> garage(clientId, request, now);
        };
    }

    /** «Mi Garaje»: a Motoria listing, an own report, or a car the client registered by hand. */
    private Optional<VehicleResolver.Resolved> garage(UUID clientId, CoverageRequests.BrokerContact request,
                                                      Instant now) {
        if (request.listingId() != null) {
            return vehicles.fromListing(request.listingId(), now);
        }
        if (request.verificationOrderId() != null) {
            return vehicles.fromReport(request.verificationOrderId(), clientId, now);
        }
        CoverageRequests.ManualVehicle manual = request.vehicle();
        return manual == null ? Optional.empty()
                : vehicles.manual(manual.plate(), manual.brand(), manual.model(), manual.year(), now);
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }
}
