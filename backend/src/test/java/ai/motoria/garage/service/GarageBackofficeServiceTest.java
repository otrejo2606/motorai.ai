package ai.motoria.garage.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.InsuranceContactStatsPort;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserContactSnapshot;
import ai.motoria.common.port.WhatsAppNoticePort;
import ai.motoria.garage.domain.GarageCar;
import ai.motoria.garage.domain.InsuranceStatus;
import ai.motoria.garage.dto.GarageRequests;
import ai.motoria.garage.dto.GarageViews;
import ai.motoria.garage.exception.GarageErrorCodes;
import ai.motoria.garage.repository.GarageCarRepository;
import ai.motoria.garage.repository.GarageReminderRepository;
import ai.motoria.garage.repository.GarageReportRepository;
import ai.motoria.garage.repository.ReminderConsentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** add-mi-garaje: counts of the pilot and marking a policy VERIFIED only with its number, dates and document. */
class GarageBackofficeServiceTest {

    private final GarageCarRepository cars = mock(GarageCarRepository.class);
    private final GarageReminderRepository reminders = mock(GarageReminderRepository.class);
    private final InsuranceContactStatsPort contacts = mock(InsuranceContactStatsPort.class);
    private final UserContactPort users = mock(UserContactPort.class);
    private GarageBackofficeService service;

    @BeforeEach
    void setUp() {
        service = new GarageBackofficeService();
        service.cars = cars;
        service.reports = mock(GarageReportRepository.class);
        service.reminders = reminders;
        service.consents = mock(ReminderConsentRepository.class);
        service.insuranceContactStatsPort = contacts;
        service.userContactPort = users;
        service.settings = GarageTestSupport.settings();
        when(reminders.findSent(any(), any(), any())).thenReturn(Optional.empty());
        when(users.findContact(any())).thenReturn(Optional.of(new UserContactSnapshot(null, "Ana Comprador", null, null)));
    }

    @Test
    void theSummaryCountsTheContactsFromTheGarage() {
        when(cars.count()).thenReturn(12L);
        when(cars.countOwners()).thenReturn(9L);
        when(cars.countWithInsurance()).thenReturn(7L);
        when(cars.countVerified()).thenReturn(1L);
        when(cars.countWithReminderConsent()).thenReturn(5L);
        when(reminders.count()).thenReturn(4L);
        when(reminders.countWhatsApp(WhatsAppNoticePort.Outcome.SENT)).thenReturn(2L);
        when(contacts.countInsuranceContacts("MI_GARAJE")).thenReturn(3L);
        assertEquals(new GarageViews.Summary(12, 9, 7, 1, 5, 4, 2, 3), service.summary());
    }

    @Test
    void verifiesAPolicyOnlyWithTheReviewedDocument() {
        GarageCar car = GarageCar.register(UUID.randomUUID(), "CR", "BCD123");
        car.declareInsurance(LocalDate.now().plusDays(20), null);
        when(cars.findByIdOptional(car.getId())).thenReturn(Optional.of(car));
        LocalDate starts = LocalDate.now().minusMonths(11);
        LocalDate expires = LocalDate.now().plusDays(25);

        assertEquals(GarageErrorCodes.GARAGE_INSURANCE_DOCUMENT_REQUIRED, assertThrows(BusinessRuleException.class,
                () -> service.verifyInsurance(car.getId(),
                        new GarageRequests.VerifyInsurance("POL-1", starts, expires, null, false), "analyst")).getCode());
        assertEquals(GarageErrorCodes.GARAGE_INSURANCE_DATE, assertThrows(InvalidRequestException.class,
                () -> service.verifyInsurance(car.getId(),
                        new GarageRequests.VerifyInsurance("POL-1", expires, starts, null, true), "analyst")).getCode());

        GarageViews.BackofficeCar view = service.verifyInsurance(car.getId(),
                new GarageRequests.VerifyInsurance("POL-1", starts, expires, "Aseguradora Demo (ficticia)", true),
                "analyst");
        assertEquals(InsuranceStatus.VERIFIED, view.insurance().status());
        assertTrue(view.insurance().current());
        assertEquals(expires, view.insurance().expiresOn());
        assertEquals("Ana Comprador", view.ownerName());
    }
}
