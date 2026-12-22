package ai.motoria.notary.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.notary.domain.NotaryConsent;
import ai.motoria.notary.domain.NotaryDocumentType;
import ai.motoria.notary.dto.AttachNotaryDocumentRequest;
import ai.motoria.notary.dto.NotaryApplicationRequest;
import ai.motoria.notary.dto.NotaryApplicationResponse;
import ai.motoria.notary.service.NotaryApplicationService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * "Trabaje con Motoria como notario": the application of the authenticated user (one per user). No public endpoint
 * exposes the identity number or the e-mail.
 */
@Path("/notary/application")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class NotaryApplicationResource {

    @Inject
    NotaryApplicationService notaryApplicationService;

    @GET
    public NotaryApplicationResponse mine() {
        return notaryApplicationService.getMine();
    }

    @Audited
    @PUT
    public NotaryApplicationResponse save(@Valid @NotNull NotaryApplicationRequest request) {
        return notaryApplicationService.saveMine(request);
    }

    @Audited
    @POST
    @Path("/submit")
    public NotaryApplicationResponse submit() {
        return notaryApplicationService.submitMine();
    }

    /** Allowed in every status (Ley 8968); see design D13. */
    @Audited
    @POST
    @Path("/consents/{consent}/withdraw")
    public NotaryApplicationResponse withdrawConsent(@PathParam("consent") NotaryConsent consent) {
        return notaryApplicationService.withdrawConsent(consent);
    }

    @Audited
    @PUT
    @Path("/documents/{type}")
    public NotaryApplicationResponse attachDocument(@PathParam("type") NotaryDocumentType type,
                                                    @Valid @NotNull AttachNotaryDocumentRequest request) {
        return notaryApplicationService.attachDocument(type, request.mediaId());
    }
}
