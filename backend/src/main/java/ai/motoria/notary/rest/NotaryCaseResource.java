package ai.motoria.notary.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.security.Roles;
import ai.motoria.notary.domain.CaseStage;
import ai.motoria.notary.domain.CheckKind;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.dto.NotaryCaseDtos.CaseDetail;
import ai.motoria.notary.dto.NotaryCaseDtos.CaseSummary;
import ai.motoria.notary.dto.NotaryCaseDtos.CheckRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.DiffView;
import ai.motoria.notary.dto.NotaryCaseDtos.DocumentRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.DraftRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.EventView;
import ai.motoria.notary.dto.NotaryCaseDtos.ExternalCaseCreated;
import ai.motoria.notary.dto.NotaryCaseDtos.ExternalCaseRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.InviteLink;
import ai.motoria.notary.dto.NotaryCaseDtos.NotaryCancelRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.ResendInviteRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.GenerateDraftRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.InvoiceRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.OfflinePaymentRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.RegistryRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.ResolveChangeRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.ReviewDocumentRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.ScheduleRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.SignRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.TermsRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.UrlView;
import ai.motoria.notary.service.ExternalCaseService;
import ai.motoria.notary.service.NotaryCaseService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The notarial file for its assigned notary (add-modulo-notarios): role NOTARY and, per file, being its notary (else 404).
 */
@Path("/notary/cases")
@RolesAllowed(Roles.NOTARY)
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class NotaryCaseResource {

    @Inject
    NotaryCaseService service;

    @Inject
    ExternalCaseService externalService;

    @GET
    public List<CaseSummary> list(@QueryParam("stage") CaseStage stage,
                                  @QueryParam("due") @DefaultValue("false") boolean due) {
        return service.list(stage, due);
    }

    @GET
    @Path("/{id}")
    public CaseDetail get(@PathParam("id") UUID id) {
        return service.get(id);
    }

    /**
     * add-tramite-notarial-externo: the notary opens the file of a vehicle that was not sold through Motoria. The
     * answer carries the invitation links of the two parties, shown only once.
     */
    @Audited
    @POST
    @Path("/external")
    public ExternalCaseCreated openExternal(@Valid @NotNull ExternalCaseRequest request) {
        return externalService.open(request);
    }

    @Audited
    @POST
    @Path("/{id}/invites/{party}/resend")
    public InviteLink resendInvite(@PathParam("id") UUID id, @PathParam("party") TransferParty party,
                                   @Valid ResendInviteRequest request) {
        return externalService.resendInvite(id, party, request);
    }

    /** Only a file the notary opened (external); a transfer born from a listing answers TRANSFER_NOT_EXTERNAL. */
    @Audited
    @POST
    @Path("/{id}/cancel")
    public CaseDetail cancel(@PathParam("id") UUID id, @Valid @NotNull NotaryCancelRequest request) {
        return externalService.cancel(id, request.reason());
    }

    @Audited
    @PUT
    @Path("/{id}/terms")
    public CaseDetail terms(@PathParam("id") UUID id, @Valid @NotNull TermsRequest request) {
        return service.updateTerms(id, request);
    }

    @Audited
    @POST
    @Path("/{id}/checks/{kind}")
    public CaseDetail check(@PathParam("id") UUID id, @PathParam("kind") CheckKind kind,
                            @Valid @NotNull CheckRequest request) {
        return service.check(id, kind, request);
    }

    @Audited
    @POST
    @Path("/{id}/documents")
    public CaseDetail upload(@PathParam("id") UUID id, @Valid @NotNull DocumentRequest request) {
        return service.uploadDocument(id, request);
    }

    @Audited
    @POST
    @Path("/{id}/documents/{documentId}/review")
    public CaseDetail review(@PathParam("id") UUID id, @PathParam("documentId") UUID documentId,
                             @Valid @NotNull ReviewDocumentRequest request) {
        return service.reviewDocument(id, documentId, request.approved(), request.reason());
    }

    @GET
    @Path("/{id}/documents/{documentId}/url")
    public UrlView documentUrl(@PathParam("id") UUID id, @PathParam("documentId") UUID documentId) {
        return service.documentUrl(id, documentId);
    }

    @Audited
    @POST
    @Path("/{id}/drafts/generate")
    public Map<String, String> generate(@PathParam("id") UUID id, @Valid @NotNull GenerateDraftRequest request) {
        return Map.of("body", service.generate(id, request.templateId()));
    }

    @Audited
    @POST
    @Path("/{id}/drafts")
    public CaseDetail saveDraft(@PathParam("id") UUID id, @Valid @NotNull DraftRequest request) {
        return service.saveDraft(id, request);
    }

    @Audited
    @POST
    @Path("/{id}/drafts/{version}/send")
    public CaseDetail send(@PathParam("id") UUID id, @PathParam("version") int version) {
        return service.sendDraft(id, version);
    }

    @GET
    @Path("/{id}/drafts/diff")
    public DiffView diff(@PathParam("id") UUID id, @QueryParam("from") int from, @QueryParam("to") int to) {
        return service.diff(id, from, to);
    }

    @GET
    @Path("/{id}/drafts/{version}/pdf")
    public UrlView pdf(@PathParam("id") UUID id, @PathParam("version") int version) {
        return service.draftPdf(id, version);
    }

    @Audited
    @POST
    @Path("/{id}/change-requests/{requestId}/resolve")
    public CaseDetail resolve(@PathParam("id") UUID id, @PathParam("requestId") UUID requestId,
                              @Valid ResolveChangeRequest request) {
        return service.resolveChange(id, requestId, request == null ? null : request.resolution());
    }

    @Audited
    @POST
    @Path("/{id}/fees/offline")
    public CaseDetail offline(@PathParam("id") UUID id, @Valid @NotNull OfflinePaymentRequest request) {
        return service.recordOfflinePayment(id, request.reference());
    }

    @Audited
    @PUT
    @Path("/{id}/invoice")
    public CaseDetail invoice(@PathParam("id") UUID id, @Valid @NotNull InvoiceRequest request) {
        return service.recordInvoice(id, request.invoiceNumber());
    }

    @Audited
    @POST
    @Path("/{id}/signing")
    public CaseDetail schedule(@PathParam("id") UUID id, @Valid @NotNull ScheduleRequest request) {
        return service.schedule(id, request);
    }

    @Audited
    @POST
    @Path("/{id}/signing/digital")
    public CaseDetail digital(@PathParam("id") UUID id) {
        service.requestDigitalSignature(id);
        return null;
    }

    @Audited
    @POST
    @Path("/{id}/deed")
    public CaseDetail sign(@PathParam("id") UUID id, @Valid @NotNull SignRequest request) {
        return service.sign(id, request);
    }

    @Audited
    @POST
    @Path("/{id}/registry")
    public CaseDetail registry(@PathParam("id") UUID id, @Valid @NotNull RegistryRequest request) {
        return service.registry(id, request);
    }

    @GET
    @Path("/{id}/events")
    public List<EventView> events(@PathParam("id") UUID id) {
        return service.events(id);
    }
}
