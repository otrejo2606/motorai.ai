package ai.motoria.messaging.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.persistence.AuditSubject;
import ai.motoria.messaging.dto.WhatsAppRequests;
import ai.motoria.messaging.dto.WhatsAppViews;
import ai.motoria.messaging.service.ConversationService;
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
 * WhatsApp page of the backoffice (add-whatsapp-asistente, design D10): conversations, take over, return to the
 * assistant, close, operator replies (only within the 24-hour window) and the simulator (only with the stub gateway).
 */
@Path("/backoffice/whatsapp")
@RolesAllowed({"BACKOFFICE", "ADMIN"})
@Produces(MediaType.APPLICATION_JSON)
public class BackofficeWhatsAppResource {

    @Inject
    ConversationService service;

    @GET
    @Path("/status")
    public WhatsAppViews.ChannelStatus status() {
        return service.status();
    }

    /** filter: BOT, HUMAN, CLOSED, UNASSIGNED (with a person, nobody assigned) or WINDOW_OPEN; empty for all. */
    @GET
    @Path("/conversations")
    public PageResponse<WhatsAppViews.ConversationSummary> list(@QueryParam("filter") String filter,
                                                                @QueryParam("page") @DefaultValue("0") int page,
                                                                @QueryParam("size") @DefaultValue("20") int size) {
        return service.list(filter, page, size, AuditSubject.current());
    }

    @GET
    @Path("/conversations/{id}")
    public WhatsAppViews.ConversationDetail get(@PathParam("id") UUID id) {
        return service.get(id, AuditSubject.current());
    }

    @Audited
    @POST
    @Path("/conversations/{id}/take-over")
    public WhatsAppViews.ConversationDetail takeOver(@PathParam("id") UUID id) {
        return service.takeOver(id, AuditSubject.current());
    }

    @Audited
    @POST
    @Path("/conversations/{id}/return-to-bot")
    public WhatsAppViews.ConversationDetail returnToBot(@PathParam("id") UUID id) {
        return service.returnToBot(id, AuditSubject.current());
    }

    @Audited
    @POST
    @Path("/conversations/{id}/close")
    public WhatsAppViews.ConversationDetail close(@PathParam("id") UUID id) {
        return service.close(id, AuditSubject.current());
    }

    @Audited
    @POST
    @Path("/conversations/{id}/messages")
    @Consumes(MediaType.APPLICATION_JSON)
    public WhatsAppViews.ConversationDetail reply(@PathParam("id") UUID id,
                                                 @Valid @NotNull WhatsAppRequests.Reply request) {
        return service.reply(id, request.text(), AuditSubject.current());
    }

    @Audited
    @POST
    @Path("/conversations/{id}/reopen-template")
    public WhatsAppViews.ConversationDetail reopenTemplate(@PathParam("id") UUID id) {
        return service.sendReopenTemplate(id, AuditSubject.current());
    }

    @Audited
    @POST
    @Path("/simulator/messages")
    @Consumes(MediaType.APPLICATION_JSON)
    public WhatsAppViews.ConversationDetail simulate(@Valid @NotNull WhatsAppRequests.SimulatedInbound request) {
        return service.simulate(request.phone(), request.name(), request.text(), AuditSubject.current());
    }
}
