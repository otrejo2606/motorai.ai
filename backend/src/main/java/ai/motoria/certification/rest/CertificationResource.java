package ai.motoria.certification.rest;

import ai.motoria.certification.dto.CertificationVerificationResponse;
import ai.motoria.certification.service.CertificationService;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.UUID;

/**
 * Public verification of a certificate printed in the report (F2 design D8).
 */
@Path("/certifications")
@Produces(MediaType.APPLICATION_JSON)
public class CertificationResource {

    @Inject
    CertificationService certificationService;

    @GET
    @Path("/{certificationId}")
    @PermitAll
    public CertificationVerificationResponse verify(@PathParam("certificationId") UUID certificationId) {
        return certificationService.verify(certificationId);
    }
}
