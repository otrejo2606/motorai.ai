package ai.motoria.partner.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.port.PartnerAppointmentSnapshot;
import ai.motoria.common.port.BookingRequest;
import ai.motoria.common.port.OperatorContext;
import ai.motoria.common.port.PartnerPublicSnapshot;
import ai.motoria.common.port.PartnerSchedulingPort;
import ai.motoria.partner.domain.Appointment;
import ai.motoria.partner.domain.AvailabilityCalculator;
import ai.motoria.partner.domain.Partner;
import ai.motoria.partner.domain.PartnerOffering;
import ai.motoria.partner.exception.PartnerErrorCodes;
import ai.motoria.partner.mapper.PartnerMapper;
import ai.motoria.partner.repository.AppointmentRepository;
import ai.motoria.partner.repository.PartnerOperatorRepository;
import ai.motoria.partner.repository.PartnerRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implementation of the shared {@link PartnerSchedulingPort} owned by the partner module (F2 design D10). Every
 * method joins the caller's transaction (inspection), so the appointment and the inspection change together.
 */
@ApplicationScoped
public class PartnerSchedulingPortAdapter implements PartnerSchedulingPort {

    @Inject
    PartnerRepository partnerRepository;

    @Inject
    PartnerOperatorRepository partnerOperatorRepository;

    @Inject
    AppointmentRepository appointmentRepository;

    @Inject
    PartnerDirectoryService partnerDirectoryService;

    @Inject
    PartnerQualityService partnerQualityService;

    @Inject
    PartnerMapper partnerMapper;

    @Inject
    PartnerSettings settings;

    @Override
    @Transactional
    public PartnerAppointmentSnapshot book(BookingRequest request) {
        Partner partner = partnerRepository.findForBooking(request.partnerId())
                .orElseThrow(() -> new NotFoundException(PartnerErrorCodes.PARTNER_NOT_FOUND, "Partner not found"));
        if (!partner.isActive()) {
            throw new BusinessRuleException(PartnerErrorCodes.PARTNER_NOT_ACTIVE, "The partner does not receive appointments");
        }
        PartnerOffering service = parseService(request.service());
        if (!partner.offers(service)) {
            throw new BusinessRuleException(PartnerErrorCodes.PARTNER_SERVICE_NOT_OFFERED, "The partner does not offer this service");
        }
        ZoneId zone = settings.zone();
        LocalDate date = request.startsAt().atZone(zone).toLocalDate();
        LocalDate today = LocalDate.now(zone);
        if (date.isBefore(today) || date.isAfter(today.plusDays(settings.maxDaysAhead()))) {
            throw new InvalidRequestException(PartnerErrorCodes.PARTNER_DATE_OUT_OF_RANGE, "The date is out of range");
        }
        List<AvailabilityCalculator.Slot> slots = partnerDirectoryService.slots(partner, date, zone);
        AvailabilityCalculator.Slot slot = AvailabilityCalculator.find(slots, request.startsAt())
                .orElseThrow(() -> new BusinessRuleException(PartnerErrorCodes.PARTNER_SLOT_UNAVAILABLE,
                        "The partner has no slot at that time"));
        if (slot.remaining() <= 0) {
            throw new BusinessRuleException(PartnerErrorCodes.PARTNER_SLOT_FULL, "The slot is full");
        }
        Appointment appointment = Appointment.book(partner.getId(), request.inspectionId(), request.sellerId(),
                request.vehicleId(), slot.startsAt(), slot.endsAt(), service);
        appointmentRepository.persist(appointment);
        try {
            appointmentRepository.flush();
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                throw new InvalidStateException(PartnerErrorCodes.PARTNER_APPOINTMENT_CONFLICT,
                        "The inspection already has an active appointment");
            }
            throw exception;
        }
        return partnerMapper.toSnapshot(appointment, partner.getLegalName());
    }

    @Override
    @Transactional
    public PartnerAppointmentSnapshot cancel(UUID appointmentId, String reason) {
        Appointment appointment = findAppointmentEntity(appointmentId);
        transition(() -> appointment.cancel(reason));
        return snapshot(appointment);
    }

    @Override
    @Transactional
    public PartnerAppointmentSnapshot checkIn(UUID appointmentId, UUID operatorId) {
        Appointment appointment = findAppointmentEntity(appointmentId);
        assertOperator(appointment, operatorId);
        transition(() -> appointment.checkIn(operatorId, Instant.now()));
        return snapshot(appointment);
    }

    @Override
    @Transactional
    public PartnerAppointmentSnapshot markNoShow(UUID appointmentId, UUID operatorId) {
        Appointment appointment = findAppointmentEntity(appointmentId);
        assertOperator(appointment, operatorId);
        transition(appointment::markNoShow);
        return snapshot(appointment);
    }

    @Override
    @Transactional
    public PartnerAppointmentSnapshot complete(UUID appointmentId, UUID operatorId) {
        Appointment appointment = findAppointmentEntity(appointmentId);
        assertOperator(appointment, operatorId);
        transition(() -> appointment.complete(Instant.now()));
        return snapshot(appointment);
    }

    @Override
    @Transactional
    public Optional<OperatorContext> operatorContext(UUID appointmentId, UUID operatorId) {
        Optional<Appointment> appointment = appointmentRepository.findByIdOptional(appointmentId);
        if (appointment.isEmpty()
                || !partnerOperatorRepository.isActiveOperator(appointment.get().getPartnerId(), operatorId)) {
            return Optional.empty();
        }
        return partnerRepository.findByIdOptional(appointment.get().getPartnerId())
                .map(partner -> new OperatorContext(
                        partner.getId(),
                        partner.getLegalName(),
                        partner.getLatitude().doubleValue(),
                        partner.getLongitude().doubleValue(),
                        partner.getGeofenceRadiusMeters(),
                        appointment.get().getStatus().name(),
                        partner.offers(PartnerOffering.MECHANICAL_CHECK)));
    }

    @Override
    @Transactional
    public void recordCaptureOutcome(UUID appointmentId, int photosTotal, int photosRejected, boolean captureAlert) {
        appointmentRepository.findByIdOptional(appointmentId).ifPresent(appointment -> {
            appointment.recordCaptureOutcome(photosTotal, photosRejected, captureAlert);
            appointmentRepository.flush();
            partnerRepository.findByIdOptional(appointment.getPartnerId()).ifPresent(partnerQualityService::refresh);
        });
    }

    @Override
    @Transactional
    public Optional<PartnerPublicSnapshot> findPartner(UUID partnerId) {
        return partnerRepository.findByIdOptional(partnerId)
                .map(partner -> new PartnerPublicSnapshot(partner.getId(), partner.getLegalName(), partner.getKind().name(),
                        partner.getProvince()));
    }

    @Override
    @Transactional
    public Optional<PartnerAppointmentSnapshot> findAppointment(UUID appointmentId) {
        return appointmentRepository.findByIdOptional(appointmentId).map(this::snapshot);
    }

    private void assertOperator(Appointment appointment, UUID operatorId) {
        if (operatorId == null || !partnerOperatorRepository.isActiveOperator(appointment.getPartnerId(), operatorId)) {
            throw new ForbiddenOperationException(PartnerErrorCodes.PARTNER_OPERATOR_NOT_ALLOWED,
                    "The user is not an active operator of this partner");
        }
    }

    private void transition(Runnable action) {
        try {
            action.run();
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(PartnerErrorCodes.PARTNER_APPOINTMENT_INVALID_STATE, exception.getMessage());
        }
    }

    private Appointment findAppointmentEntity(UUID appointmentId) {
        return appointmentRepository.findByIdOptional(appointmentId)
                .orElseThrow(() -> new NotFoundException(PartnerErrorCodes.PARTNER_APPOINTMENT_NOT_FOUND,
                        "Appointment not found"));
    }

    private PartnerAppointmentSnapshot snapshot(Appointment appointment) {
        String name = partnerRepository.findByIdOptional(appointment.getPartnerId())
                .map(Partner::getLegalName)
                .orElse(null);
        return partnerMapper.toSnapshot(appointment, name);
    }

    private PartnerOffering parseService(String service) {
        try {
            return PartnerOffering.valueOf(service == null ? PartnerOffering.PHOTO_SESSION.name() : service);
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(PartnerErrorCodes.PARTNER_SERVICE_NOT_OFFERED, "Unknown service");
        }
    }
}
