package ai.motoria.garage.service;

import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.WhatsAppNoticePort;
import ai.motoria.garage.domain.GarageCar;
import ai.motoria.garage.domain.GarageReminder;
import ai.motoria.garage.domain.InsuranceStatus;
import ai.motoria.garage.domain.ReminderKind;
import ai.motoria.garage.repository.GarageCarRepository;
import ai.motoria.garage.repository.GarageReminderRepository;
import ai.motoria.garage.repository.ReminderConsentRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

/**
 * The voluntary reminder of «Mi Garaje» (Plan maestro: «Probar un aviso voluntario 30 días antes de renovar»). Once a day,
 * for each car whose insurance expires within {@code motoria.garage.reminders.days-before} days and whose owner keeps the
 * permission: an entry in the inbox and, if the owner gave WhatsApp its consent, the approved template through the
 * messaging module (only recorded while proactive templates are off). One reminder per car and expiry date.
 */
@ApplicationScoped
public class GarageReminderService {

    static final String LINK = "/mi-garaje";
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Inject
    GarageCarRepository cars;

    @Inject
    GarageReminderRepository reminders;

    @Inject
    ReminderConsentRepository consents;

    @Inject
    NotificationPort notificationPort;

    @Inject
    WhatsAppNoticePort whatsAppNoticePort;

    @Inject
    GarageSettings settings;

    /** Cars due for a reminder today (expiry between today and today plus the configured days). */
    @Transactional
    public List<UUID> due(LocalDate today) {
        return cars.dueForInsuranceReminder(today, today.plusDays(settings.daysBefore()), settings.batch()).stream()
                .map(GarageCar::getId).toList();
    }

    /**
     * Sends the reminder of one car in its own transaction; checks again every rule, so a second run, a changed date or
     * a withdrawn permission never send twice or without permission.
     *
     * @return true when a reminder was sent
     */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public boolean remind(UUID carId, LocalDate today, Instant now) {
        GarageCar car = cars.findByIdOptional(carId).orElse(null);
        if (car == null || car.getInsuranceExpiresOn() == null) {
            return false;
        }
        LocalDate dueOn = car.getInsuranceExpiresOn();
        if (dueOn.isBefore(today) || dueOn.isAfter(today.plusDays(settings.daysBefore()))) {
            return false;
        }
        if (!consents.granted(car.getOwnerId()) || reminders.exists(carId, ReminderKind.INSURANCE_EXPIRY, dueOn)) {
            return false;
        }
        GarageReminder reminder = GarageReminder.sent(carId, car.getOwnerId(), ReminderKind.INSURANCE_EXPIRY, dueOn, now);
        reminders.persist(reminder);
        notificationPort.notify(car.getOwnerId(), NotificationPort.NotificationType.GARAGE_REMINDER, title(),
                body(car, dueOn), LINK);
        WhatsAppNoticePort.Outcome outcome;
        try {
            outcome = whatsAppNoticePort.send(car.getOwnerId(), WhatsAppNoticePort.Notice.INSURANCE_RENEWAL,
                    whatsappText(car, dueOn));
        } catch (RuntimeException exception) {
            Log.warnv("garage.reminder.whatsapp.failed error={0}", exception.getClass().getSimpleName());
            outcome = WhatsAppNoticePort.Outcome.FAILED;
        }
        reminder.whatsapp(outcome);
        Log.infov("garage.reminder.sent kind={0} whatsapp={1}", ReminderKind.INSURANCE_EXPIRY, outcome);
        return true;
    }

    static String title() {
        return "El seguro de su carro vence pronto";
    }

    static String body(GarageCar car, LocalDate dueOn) {
        String source = car.getInsuranceStatus() == InsuranceStatus.VERIFIED ? "póliza verificada"
                : "fecha declarada por usted";
        String text = "El seguro de " + car.label() + " vence el " + DATE.format(dueOn) + " (" + source + ")."
                + " Si quiere renovarlo, en Mi Garaje puede solicitar contacto con la corredora."
                + " Puede retirar el permiso de avisos cuando quiera.";
        return text.length() > 600 ? text.substring(0, 600) : text;
    }

    static String whatsappText(GarageCar car, LocalDate dueOn) {
        return "el seguro de " + car.label() + " vence el " + DATE.format(dueOn);
    }
}
