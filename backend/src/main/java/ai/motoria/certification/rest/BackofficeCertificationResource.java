package ai.motoria.certification.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.certification.dto.CertificationVerificationResponse;
import ai.motoria.certification.dto.RevokeCertificationRequest;
import ai.motoria.certification.service.CertificationService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.UUID;

/**
 * Revocation of a certificate by the backoffice with a reason (F2 design D8).
 */
@Path("/backoffice/certifications")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({"BACKOFFICE", "ADMIN"})
public class BackofficeCertificationResource {

    @Inject
    CertificationService certificationService;

    @Audited
    @POST
    @Path("/{certificationId}/revoke")
    public CertificationVerificationResponse revoke(@PathParam("certificationId") UUID certificationId,
                                                    @Valid RevokeCertificationRequest request) {
        return certificationService.revoke(certificationId, request.reason().trim());
    }
}
