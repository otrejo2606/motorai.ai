package ai.motoria.garage.service;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.InsuranceContactStatsPort;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserContactSnapshot;
import ai.motoria.common.port.WhatsAppNoticePort;
import ai.motoria.garage.domain.GarageCar;
import ai.motoria.garage.domain.ReminderKind;
import ai.motoria.garage.dto.GarageRequests;
import ai.motoria.garage.dto.GarageViews;
import ai.motoria.garage.exception.GarageErrorCodes;
import ai.motoria.garage.repository.GarageCarRepository;
import ai.motoria.garage.repository.GarageReminderRepository;
import ai.motoria.garage.repository.GarageReportRepository;
import ai.motoria.garage.repository.ReminderConsentRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Backoffice view of «Mi Garaje» (add-mi-garaje): read-only counts and list (the pilot measures how many owners register,
 * declare their insurance, accept reminders and ask the broker for contact) and the only write, marking a policy as
 * VERIFIED once its number and dates were checked against the issued document.
 */
@ApplicationScoped
public class GarageBackofficeService {

    static final String GARAGE_ORIGIN = "MI_GARAJE";

    @Inject
    GarageCarRepository cars;

    @Inject
    GarageReportRepository reports;

    @Inject
    GarageReminderRepository reminders;

    @Inject
    ReminderConsentRepository consents;

    @Inject
    InsuranceContactStatsPort insuranceContactStatsPort;

    @Inject
    UserContactPort userContactPort;

    @Inject
    GarageSettings settings;

    @Transactional
    public GarageViews.Summary summary() {
        return new GarageViews.Summary(cars.count(), cars.countOwners(), cars.countWithInsurance(), cars.countVerified(),
                cars.countWithReminderConsent(), reminders.count(),
                reminders.countWhatsApp(WhatsAppNoticePort.Outcome.SENT),
                insuranceContactStatsPort.countInsuranceContacts(GARAGE_ORIGIN));
    }

    @Transactional
    public PageResponse<GarageViews.BackofficeCar> list(GarageCarRepository.Filter filter, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        PanacheQuery<GarageCar> query = cars.backoffice(filter, safePage, safeSize);
        LocalDate today = today();
        List<GarageViews.BackofficeCar> items = query.list().stream().map(car -> view(car, today)).toList();
        return new PageResponse<>(items, safePage, safeSize, query.count());
    }

    @Transactional
    public GarageViews.BackofficeCar verifyInsurance(UUID carId, GarageRequests.VerifyInsurance request,
                                                     String verifiedBy) {
        GarageCar car = cars.findByIdOptional(carId)
                .orElseThrow(() -> new NotFoundException(GarageErrorCodes.GARAGE_CAR_NOT_FOUND, "Car not found"));
        if (!request.documentReviewed()) {
            throw new BusinessRuleException(GarageErrorCodes.GARAGE_INSURANCE_DOCUMENT_REQUIRED,
                    "Check the issued policy document before marking it verified");
        }
        try {
            car.verifyInsurance(request.policyNumber(), request.startsOn(), request.expiresOn(), request.insurer(),
                    verifiedBy, Instant.now());
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(GarageErrorCodes.GARAGE_INSURANCE_DATE, exception.getMessage());
        }
        Log.info("garage.insurance.verified");
        return view(car, today());
    }

    private GarageViews.BackofficeCar view(GarageCar car, LocalDate today) {
        String ownerName = userContactPort.findContact(car.getOwnerId()).map(UserContactSnapshot::fullName).orElse(null);
        var reminder = car.getInsuranceExpiresOn() == null ? null
                : reminders.findSent(car.getId(), ReminderKind.INSURANCE_EXPIRY, car.getInsuranceExpiresOn()).orElse(null);
        return new GarageViews.BackofficeCar(car.getId(), car.getPlate(), car.getBrand(), car.getModel(),
                car.getModelYear(), car.getNickname(), ownerName,
                GarageViewMapper.insurance(car, reminder, today, settings.daysBefore()),
                consents.granted(car.getOwnerId()), reports.countVisible(car.getId()), reminders.countByCar(car.getId()),
                car.getCreatedAt());
    }

    private LocalDate today() {
        return LocalDate.now(settings.zone());
    }
}
