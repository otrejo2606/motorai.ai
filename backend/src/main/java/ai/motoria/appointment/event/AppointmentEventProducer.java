package ai.motoria.appointment.event;

import ai.motoria.appointment.domain.Appointment;
import ai.motoria.common.event.DomainEventPublisher;
import ai.motoria.common.event.EventType;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Domain events of the appointment module through the transactional outbox (add-citas-y-compraventa, design D10).
 * Limitation: the notification module has no consumer for them and no e-mail channel yet, so today nobody is told by
 * e-mail; the parties see the changes in «Mis citas» and the operators in the backoffice tray.
 */
@ApplicationScoped
public class AppointmentEventProducer {

    static final String MODULE = "appointment";

    @Inject
    DomainEventPublisher eventPublisher;

    public void requested(Appointment appointment) {
        publish(EventType.APPOINTMENT_REQUESTED, appointment);
    }

    public void confirmed(Appointment appointment) {
        publish(EventType.APPOINTMENT_CONFIRMED, appointment);
    }

    public void rescheduleProposed(Appointment appointment) {
        publish(EventType.APPOINTMENT_RESCHEDULE_PROPOSED, appointment);
    }

    public void cancelled(Appointment appointment) {
        publish(EventType.APPOINTMENT_CANCELLED, appointment);
    }

    private void publish(EventType type, Appointment appointment) {
        eventPublisher.publish(type, MODULE, appointment.getId(), new AppointmentPayload(
                appointment.getId(),
                appointment.getListingId(),
                appointment.getVehicleId(),
                appointment.getBuyerId(),
                appointment.getSellerId(),
                appointment.getSafePointId(),
                appointment.getStatus(),
                appointment.getStartsAt(),
                appointment.getEndsAt(),
                appointment.getProposedStartsAt()));
    }
}
