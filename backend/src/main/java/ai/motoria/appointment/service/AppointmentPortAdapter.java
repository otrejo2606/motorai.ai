package ai.motoria.appointment.service;

import ai.motoria.appointment.repository.AppointmentRepository;
import ai.motoria.common.port.AppointmentPort;
import ai.motoria.common.port.AppointmentSnapshot;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Lets the notary module check the visit a transfer comes from without depending on the appointment module.
 */
@ApplicationScoped
public class AppointmentPortAdapter implements AppointmentPort {

    @Inject
    AppointmentRepository appointmentRepository;

    @Override
    @Transactional
    public Optional<AppointmentSnapshot> findAppointment(UUID appointmentId) {
        return appointmentRepository.findByIdOptional(appointmentId)
                .map(appointment -> new AppointmentSnapshot(
                        appointment.getId(),
                        appointment.getListingId(),
                        appointment.getVehicleId(),
                        appointment.getSellerId(),
                        appointment.getBuyerId(),
                        appointment.getStatus().name(),
                        appointment.getStartsAt()));
    }
}
