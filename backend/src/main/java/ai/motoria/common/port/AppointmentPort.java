package ai.motoria.common.port;

import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code appointment} (add-citas-y-compraventa, design D1). The notary module reads the appointment a
 * transfer request comes from: who are the buyer and the seller and whether they already saw the vehicle.
 */
public interface AppointmentPort {

    Optional<AppointmentSnapshot> findAppointment(UUID appointmentId);
}
