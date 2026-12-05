package ai.motoria.common.port;

import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code partner} (F2 design D10). Every appointment transition goes through the inspection module,
 * which calls this port inside its own transaction, so the appointment and the inspection change together.
 * Methods throw {@code MotoriaException} subclasses with stable codes (PARTNER_*).
 */
public interface PartnerSchedulingPort {

    /**
     * Reserves a slot of an ACTIVE partner without exceeding its capacity (the partner row is locked).
     */
    PartnerAppointmentSnapshot book(BookingRequest request);

    PartnerAppointmentSnapshot cancel(UUID appointmentId, String reason);

    /**
     * The operator must be an active operator of the appointment's partner.
     */
    PartnerAppointmentSnapshot checkIn(UUID appointmentId, UUID operatorId);

    PartnerAppointmentSnapshot markNoShow(UUID appointmentId, UUID operatorId);

    PartnerAppointmentSnapshot complete(UUID appointmentId, UUID operatorId);

    /**
     * Empty when the user is not an active operator of the appointment's partner.
     */
    Optional<OperatorContext> operatorContext(UUID appointmentId, UUID operatorId);

    /**
     * Stores the quality data of a finished capture and refreshes the partner quality alert.
     */
    void recordCaptureOutcome(UUID appointmentId, int photosTotal, int photosRejected, boolean captureAlert);

    Optional<PartnerPublicSnapshot> findPartner(UUID partnerId);

    Optional<PartnerAppointmentSnapshot> findAppointment(UUID appointmentId);
}
