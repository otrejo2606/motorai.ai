package ai.motoria.garage.service;

import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.WhatsAppNoticePort;
import ai.motoria.garage.domain.GarageCar;
import ai.motoria.garage.domain.GarageReminder;
import ai.motoria.garage.domain.ReminderKind;
import ai.motoria.garage.repository.GarageCarRepository;
import ai.motoria.garage.repository.GarageReminderRepository;
import ai.motoria.garage.repository.ReminderConsentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-mi-garaje: the voluntary reminder 30 days before the expiry, only with the permission, once per car and date, in
 * the inbox and through WhatsApp when the person authorized it (only recorded while the templates are off).
 */
class GarageReminderServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 21);
    private final GarageCarRepository cars = mock(GarageCarRepository.class);
    private final GarageReminderRepository reminders = mock(GarageReminderRepository.class);
    private final ReminderConsentRepository consents = mock(ReminderConsentRepository.class);
    private final NotificationPort notifications = mock(NotificationPort.class);
    private final WhatsAppNoticePort whatsapp = mock(WhatsAppNoticePort.class);
    private final UUID owner = UUID.randomUUID();
    private GarageReminderService service;

    @BeforeEach
    void setUp() {
        service = new GarageReminderService();
        service.cars = cars;
        service.reminders = reminders;
        service.consents = consents;
        service.notificationPort = notifications;
        service.whatsAppNoticePort = whatsapp;
        service.settings = GarageTestSupport.settings();
        when(consents.granted(owner)).thenReturn(true);
        when(whatsapp.send(any(), any(), anyString())).thenReturn(WhatsAppNoticePort.Outcome.DISABLED);
    }

    private GarageCar car(LocalDate expires) {
        GarageCar car = GarageCar.register(owner, "CR", "BCD123");
        car.describe(null, null, "Toyota", "Corolla", 2019, null, null, 2027);
        car.declareInsurance(expires, null);
        when(cars.findByIdOptional(car.getId())).thenReturn(Optional.of(car));
        return car;
    }

    @Test
    void sendsTheReminderToTheInboxAndRecordsWhatsApp() {
        GarageCar car = car(TODAY.plusDays(25));
        assertTrue(service.remind(car.getId(), TODAY, Instant.now()));

        ArgumentCaptor<GarageReminder> saved = ArgumentCaptor.forClass(GarageReminder.class);
        verify(reminders).persist(saved.capture());
        assertEquals(TODAY.plusDays(25), saved.getValue().getDueOn());
        assertEquals(ReminderKind.INSURANCE_EXPIRY, saved.getValue().getKind());
        assertEquals(WhatsAppNoticePort.Outcome.DISABLED, saved.getValue().getWhatsapp());
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(notifications).notify(eq(owner), eq(NotificationPort.NotificationType.GARAGE_REMINDER), anyString(),
                body.capture(), eq("/mi-garaje"));
        assertTrue(body.getValue().contains("15/01/2027"));
        assertTrue(body.getValue().contains("declarada por usted"));
        verify(whatsapp).send(owner, WhatsAppNoticePort.Notice.INSURANCE_RENEWAL,
                "el seguro de Toyota Corolla BCD123 vence el 15/01/2027");
    }

    @Test
    void neverWithoutPermissionTwiceOrOutsideTheWindow() {
        GarageCar early = car(TODAY.plusDays(31));
        assertFalse(service.remind(early.getId(), TODAY, Instant.now()));
        GarageCar expired = car(TODAY.minusDays(1));
        assertFalse(service.remind(expired.getId(), TODAY, Instant.now()));
        GarageCar sent = car(TODAY.plusDays(10));
        when(reminders.exists(sent.getId(), ReminderKind.INSURANCE_EXPIRY, TODAY.plusDays(10))).thenReturn(true);
        assertFalse(service.remind(sent.getId(), TODAY, Instant.now()));
        GarageCar withdrawn = car(TODAY.plusDays(10));
        when(consents.granted(owner)).thenReturn(false);
        assertFalse(service.remind(withdrawn.getId(), TODAY, Instant.now()));
        verify(reminders, never()).persist(any(GarageReminder.class));
        verify(notifications, never()).notify(any(), any(), anyString(), anyString(), anyString());
    }

    @Test
    void aWhatsAppFailureKeepsTheInboxReminder() {
        GarageCar car = car(TODAY.plusDays(30));
        when(whatsapp.send(any(), any(), anyString())).thenThrow(new IllegalStateException("down"));
        assertTrue(service.remind(car.getId(), TODAY, Instant.now()));
        ArgumentCaptor<GarageReminder> saved = ArgumentCaptor.forClass(GarageReminder.class);
        verify(reminders).persist(saved.capture());
        assertEquals(WhatsAppNoticePort.Outcome.FAILED, saved.getValue().getWhatsapp());
    }

    @Test
    void theJobAsksForTheWindowAndGoesOnAfterAFailure() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        GarageReminderService reminderService = mock(GarageReminderService.class);
        when(reminderService.due(TODAY)).thenReturn(List.of(first, second));
        when(reminderService.remind(eq(first), eq(TODAY), any())).thenThrow(new IllegalStateException("duplicate"));
        when(reminderService.remind(eq(second), eq(TODAY), any())).thenReturn(true);
        GarageJobs jobs = new GarageJobs();
        jobs.reminderService = reminderService;
        jobs.settings = GarageTestSupport.settings();
        assertEquals(1, jobs.run(TODAY, Instant.now()));

        GarageCar due = car(TODAY.plusDays(5));
        when(cars.dueForInsuranceReminder(TODAY, TODAY.plusDays(30), 50)).thenReturn(List.of(due));
        assertEquals(List.of(due.getId()), service.due(TODAY));
    }
}
