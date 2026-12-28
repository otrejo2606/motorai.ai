package ai.motoria.notary.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.security.Roles;
import ai.motoria.notary.domain.AlertFilter;
import ai.motoria.notary.domain.NotaryCredential;
import ai.motoria.notary.domain.NotaryDocumentType;
import ai.motoria.notary.domain.NotaryStatus;
import ai.motoria.notary.dto.AdminNotaryDetailResponse;
import ai.motoria.notary.dto.AdminNotarySummaryResponse;
import ai.motoria.notary.dto.NotaryDecisionRequest;
import ai.motoria.notary.dto.NotaryDocumentViewResponse;
import ai.motoria.notary.dto.NotaryReinstateRequest;
import ai.motoria.notary.dto.ReviewNotaryDocumentRequest;
import ai.motoria.notary.dto.VerifyCredentialRequest;
import ai.motoria.notary.service.NotaryReviewService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.UUID;

/**
 * Backoffice queue "Notarios" (design D3): only ADMIN, as the owner decided. The ADMIN checks each certification by
 * hand against the public DNN and Colegio lookups.
 */
@Path("/admin/notaries")
@RolesAllowed(Roles.ADMIN)
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AdminNotaryResource {

    @Inject
    NotaryReviewService notaryReviewService;

    /**
     * @param status empty lists every status except DRAFT
     * @param alert  ANY (default), EXPIRING_SOON or EXPIRED
     */
    @GET
    public PageResponse<AdminNotarySummaryResponse> list(@QueryParam("status") NotaryStatus status,
                                                         @QueryParam("alert") AlertFilter alert,
                                                         @QueryParam("page") @DefaultValue("0") int page,
                                                         @QueryParam("size") @DefaultValue("20") int size) {
        return notaryReviewService.list(status, alert, page, size);
    }

    @GET
    @Path("/{applicationId}")
    public AdminNotaryDetailResponse detail(@PathParam("applicationId") UUID applicationId) {
        return notaryReviewService.detail(applicationId);
    }

    @Audited
    @POST
    @Path("/{applicationId}/credentials/{credential}")
    public AdminNotaryDetailResponse verifyCredential(@PathParam("applicationId") UUID applicationId,
                                                      @PathParam("credential") NotaryCredential credential,
                                                      @Valid @NotNull VerifyCredentialRequest request) {
        return notaryReviewService.verifyCredential(applicationId, credential, request.verified());
    }

    @Audited
    @POST
    @Path("/{applicationId}/documents/{type}/review")
    public AdminNotaryDetailResponse reviewDocument(@PathParam("applicationId") UUID applicationId,
                                                    @PathParam("type") NotaryDocumentType type,
                                                    @Valid @NotNull ReviewNotaryDocumentRequest request) {
        return notaryReviewService.reviewDocument(applicationId, type, request.decision(), request.reason());
    }

    @GET
    @Path("/{applicationId}/documents/{type}/view")
    public NotaryDocumentViewResponse viewDocument(@PathParam("applicationId") UUID applicationId,
                                                   @PathParam("type") NotaryDocumentType type) {
        return notaryReviewService.viewDocument(applicationId, type);
    }

    @Audited
    @POST
    @Path("/{applicationId}/approve")
    public AdminNotaryDetailResponse approve(@PathParam("applicationId") UUID applicationId) {
        return notaryReviewService.approve(applicationId);
    }

    @Audited
    @POST
    @Path("/{applicationId}/reject")
    public AdminNotaryDetailResponse reject(@PathParam("applicationId") UUID applicationId,
                                            @Valid @NotNull NotaryDecisionRequest request) {
        return notaryReviewService.reject(applicationId, request.reason());
    }

    @Audited
    @POST
    @Path("/{applicationId}/request-changes")
    public AdminNotaryDetailResponse requestChanges(@PathParam("applicationId") UUID applicationId,
                                                    @Valid @NotNull NotaryDecisionRequest request) {
        return notaryReviewService.requestChanges(applicationId, request.reason());
    }

    @Audited
    @POST
    @Path("/{applicationId}/suspend")
    public AdminNotaryDetailResponse suspend(@PathParam("applicationId") UUID applicationId,
                                             @Valid @NotNull NotaryDecisionRequest request) {
        return notaryReviewService.suspend(applicationId, request.reason());
    }

    @Audited
    @POST
    @Path("/{applicationId}/reinstate")
    public AdminNotaryDetailResponse reinstate(@PathParam("applicationId") UUID applicationId,
                                               @Valid NotaryReinstateRequest request) {
        return notaryReviewService.reinstate(applicationId, request == null ? null : request.reason());
    }
}
