package ai.motoria.inspection.service;

import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.OperatorContext;
import ai.motoria.common.port.PartnerSchedulingPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.security.Roles;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.exception.InspectionErrorCodes;
import ai.motoria.inspection.repository.InspectionRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.UUID;

/**
 * Ownership and operator checks shared by the inspection services. Callers run inside a transaction.
 */
@ApplicationScoped
public class InspectionAccess {

    @Inject
    InspectionRepository inspectionRepository;

    @Inject
    PartnerSchedulingPort partnerSchedulingPort;

    @Inject
    CurrentUser currentUser;

    public Inspection find(UUID inspectionId) {
        return inspectionRepository.findByIdOptional(inspectionId)
                .orElseThrow(() -> new NotFoundException(InspectionErrorCodes.INSPECTION_NOT_FOUND, "Inspection not found"));
    }

    public Inspection findForUpdate(UUID inspectionId) {
        return inspectionRepository.findForUpdate(inspectionId)
                .orElseThrow(() -> new NotFoundException(InspectionErrorCodes.INSPECTION_NOT_FOUND, "Inspection not found"));
    }

    public boolean isSeller(Inspection inspection) {
        return currentUser.optionalId().map(id -> id.equals(inspection.getSellerId())).orElse(false);
    }

    /**
     * Only the seller who owns the listing (or an ADMIN) acts on the inspection as seller.
     */
    public void assertSeller(Inspection inspection) {
        if (!isSeller(inspection) && !currentUser.hasRole(Roles.ADMIN)) {
            throw new ForbiddenOperationException(InspectionErrorCodes.INSPECTION_ACCESS_DENIED,
                    "Access denied to inspection " + inspection.getId());
        }
    }

    /**
     * The caller must be an active operator of the partner of the inspection's appointment.
     */
    public OperatorContext assertOperator(Inspection inspection) {
        UUID operatorId = currentUser.id();
        if (inspection.getAppointmentId() == null) {
            throw new ForbiddenOperationException(InspectionErrorCodes.INSPECTION_OPERATOR_NOT_ALLOWED,
                    "The inspection has no appointment");
        }
        return partnerSchedulingPort.operatorContext(inspection.getAppointmentId(), operatorId)
                .orElseThrow(() -> new ForbiddenOperationException(InspectionErrorCodes.INSPECTION_OPERATOR_NOT_ALLOWED,
                        "The user is not an operator of the partner of this appointment"));
    }

    public UUID currentUserId() {
        return currentUser.id();
    }

    public boolean isBackoffice() {
        return currentUser.isBackoffice();
    }
}
