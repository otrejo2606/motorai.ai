package ai.motoria.appointment.service;

import ai.motoria.appointment.domain.SafePoint;
import ai.motoria.appointment.domain.WeeklyWindow;
import ai.motoria.appointment.dto.SafePointRequest;
import ai.motoria.appointment.dto.SafePointResponse;
import ai.motoria.appointment.exception.AppointmentErrorCodes;
import ai.motoria.appointment.repository.SafePointRepository;
import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.UniqueViolations;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Catalog of safe points (add-citas-y-compraventa, design D2): the buyer sees the active ones; the backoffice sees all;
 * only an ADMIN creates and edits them (the REST layer enforces the role).
 */
@ApplicationScoped
public class SafePointService {

    @Inject
    SafePointRepository safePointRepository;

    @Inject
    AppointmentSettings settings;

    @Transactional
    public List<SafePointResponse> listActive() {
        return safePointRepository.listByCountry(settings.country(), true).stream()
                .map(AppointmentViews::toResponse)
                .toList();
    }

    @Transactional
    public List<SafePointResponse> listAll() {
        return safePointRepository.listByCountry(settings.country(), false).stream()
                .map(AppointmentViews::toResponse)
                .toList();
    }

    @Audited
    @Transactional
    public SafePointResponse create(SafePointRequest request) {
        List<WeeklyWindow> hours = WindowParser.parse(request.openingHours(),
                AppointmentErrorCodes.APPOINTMENT_SAFE_POINT_INVALID);
        String name = request.name().trim();
        assertNameFree(name, null);
        SafePoint point = SafePoint.create(settings.country(), name, request.province(), request.canton().trim(),
                request.address().trim(), hours, Boolean.TRUE.equals(request.active()));
        persist(point);
        return AppointmentViews.toResponse(point);
    }

    @Audited
    @Transactional
    public SafePointResponse update(UUID id, SafePointRequest request) {
        SafePoint point = find(id);
        List<WeeklyWindow> hours = WindowParser.parse(request.openingHours(),
                AppointmentErrorCodes.APPOINTMENT_SAFE_POINT_INVALID);
        String name = request.name().trim();
        assertNameFree(name, id);
        point.update(name, request.province(), request.canton().trim(), request.address().trim(), hours,
                Boolean.TRUE.equals(request.active()));
        persist(point);
        return AppointmentViews.toResponse(point);
    }

    SafePoint find(UUID id) {
        return safePointRepository.findByIdOptional(id)
                .orElseThrow(() -> new NotFoundException(AppointmentErrorCodes.APPOINTMENT_SAFE_POINT_NOT_FOUND,
                        "Safe point not found"));
    }

    private void assertNameFree(String name, UUID excludedId) {
        if (safePointRepository.nameTaken(settings.country(), name, excludedId)) {
            throw nameTaken();
        }
    }

    private void persist(SafePoint point) {
        try {
            safePointRepository.persistAndFlush(point);
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                throw nameTaken();
            }
            throw exception;
        }
    }

    private static InvalidStateException nameTaken() {
        return new InvalidStateException(AppointmentErrorCodes.APPOINTMENT_SAFE_POINT_NAME_TAKEN,
                "There is already a safe point with that name");
    }
}
