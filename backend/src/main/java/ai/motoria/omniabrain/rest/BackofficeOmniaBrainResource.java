package ai.motoria.omniabrain.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.omniabrain.domain.LogDirection;
import ai.motoria.omniabrain.domain.OutboundStatus;
import ai.motoria.omniabrain.dto.OmniaBrainRequests;
import ai.motoria.omniabrain.dto.OmniaBrainViews;
import ai.motoria.omniabrain.integration.OmniaBrainEventTypes;
import ai.motoria.omniabrain.service.InboundWebhookService;
import ai.motoria.omniabrain.service.OmniaBrainBackofficeService;
import ai.motoria.omniabrain.service.OmniaBrainSettings;
import ai.motoria.omniabrain.service.OmniaBrainSimulator;
import ai.motoria.common.port.ExternalChargePort;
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

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Backoffice page «Integración OmniaBrain». Money and contract actions are ADMIN only. */
@Path("/backoffice/integrations/omniabrain")
@RolesAllowed({"BACKOFFICE", "ADMIN"})
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class BackofficeOmniaBrainResource {

    @Inject
    OmniaBrainBackofficeService service;

    @Inject
    OmniaBrainSimulator simulator;

    @Inject
    OmniaBrainSettings settings;

    @Inject
    ExternalChargePort charges;

    @GET
    @Path("/status")
    public OmniaBrainViews.Status status() {
        return service.status();
    }

    @GET
    @Path("/outbox")
    public PageResponse<OmniaBrainViews.Outbound> outbox(@QueryParam("status") String status,
                                                         @QueryParam("type") String type,
                                                         @QueryParam("page") @DefaultValue("0") int page,
                                                         @QueryParam("size") @DefaultValue("50") int size) {
        return service.outbox(parse(OutboundStatus.class, status), type, page, size);
    }

    @Audited
    @POST
    @Path("/outbox/{id}/retry")
    public OmniaBrainViews.Outbound retry(@PathParam("id") UUID id) {
        return service.retry(id);
    }

    @Audited
    @POST
    @Path("/outbox/{id}/handled")
    public OmniaBrainViews.Outbound handled(@PathParam("id") UUID id) {
        return service.markHandled(id);
    }

    @GET
    @Path("/log")
    public PageResponse<OmniaBrainViews.LogEntry> log(@QueryParam("direction") String direction,
                                                      @QueryParam("page") @DefaultValue("0") int page,
                                                      @QueryParam("size") @DefaultValue("50") int size) {
        return service.log(parse(LogDirection.class, direction), page, size);
    }

    @GET
    @Path("/alerts")
    public List<OmniaBrainViews.Alert> alerts(@QueryParam("open") @DefaultValue("true") boolean open) {
        return service.alerts(open);
    }

    @Audited
    @POST
    @Path("/alerts/{id}/resolve")
    public OmniaBrainViews.Alert resolve(@PathParam("id") UUID id) {
        return service.resolveAlert(id);
    }

    @Audited
    @POST
    @Path("/reconciliation/run")
    public Map<String, Integer> reconcile() {
        return Map.of("alerts", service.reconcileNow());
    }

    @Audited
    @POST
    @Path("/charges/{chargeId}/mark-paid")
    @RolesAllowed("ADMIN")
    public Map<String, String> markPaid(@PathParam("chargeId") UUID chargeId,
                                        @Valid @NotNull OmniaBrainRequests.MarkChargePaid request) {
        return Map.of("outcome", service.markChargePaid(chargeId, request));
    }

    @Audited
    @POST
    @Path("/charges/{chargeId}/mark-refunded")
    @RolesAllowed("ADMIN")
    public Map<String, String> markRefunded(@PathParam("chargeId") UUID chargeId,
                                            @Valid @NotNull OmniaBrainRequests.MarkChargeRefunded request) {
        return Map.of("outcome", service.markChargeRefunded(chargeId, request));
    }

    @GET
    @Path("/contracts")
    public List<OmniaBrainViews.Contract> contracts() {
        return service.contracts();
    }

    @Audited
    @PUT
    @Path("/contracts/{dealerId}")
    @RolesAllowed("ADMIN")
    public OmniaBrainViews.Contract setContract(@PathParam("dealerId") UUID dealerId,
                                                @Valid @NotNull OmniaBrainRequests.SetContract request) {
        return service.setContract(dealerId, request);
    }

    // ---------- simulator (demo only) ----------

    @Audited
    @POST
    @Path("/simulator/charge")
    public OmniaBrainViews.Simulation simulateCharge(@Valid @NotNull OmniaBrainRequests.SimulateCharge request) {
        requireSimulator();
        charges.simulatePayment(request.chargeId(), request.paid());
        return new OmniaBrainViews.Simulation("OK", request.paid() ? "PAID" : "FAILED");
    }

    @Audited
    @POST
    @Path("/simulator/contracts/{dealerId}")
    public OmniaBrainViews.Simulation simulateContract(@PathParam("dealerId") UUID dealerId,
                                                      @Valid @NotNull OmniaBrainRequests.SetContract request) {
        requireSimulator();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("customerReference", dealerId.toString());
        data.put("contractRef", request.contractRef());
        data.put("status", request.status());
        data.put("plan", request.plan());
        if (request.maxListings() != null) {
            data.put("limits", Map.of("maxListings", request.maxListings()));
        }
        if (request.periodEnd() != null) {
            data.put("periodEnd", request.periodEnd().toString());
        }
        return result(simulator.emit(OmniaBrainEventTypes.CONTRACT_STATUS_CHANGED, data));
    }

    @Audited
    @POST
    @Path("/simulator/ticket")
    public OmniaBrainViews.Simulation simulateTicket(@Valid @NotNull OmniaBrainRequests.SimulateTicket request) {
        requireSimulator();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("caseReference", request.caseReference());
        data.put("status", request.status());
        data.put("note", request.note());
        data.put("clause", request.clause());
        data.put("authorizedAmount", request.authorizedAmount() == null ? null : request.authorizedAmount().toPlainString());
        data.put("deductible", request.deductible() == null ? null : request.deductible().toPlainString());
        data.put("workshop", request.workshop());
        data.put("preexistingAuthorization", request.preexistingAuthorization());
        return result(simulator.emit(OmniaBrainEventTypes.TICKET_STATUS_CHANGED, data));
    }

    @Audited
    @POST
    @Path("/simulator/reconciliation")
    public OmniaBrainViews.Simulation simulateReconciliation(
            @Valid @NotNull OmniaBrainRequests.SimulateReconciliation request) {
        requireSimulator();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reconciliationId", request.reconciliationId().toString());
        data.put("note", request.note());
        data.put("confirmedAt", Instant.now().toString());
        return result(simulator.emit(OmniaBrainEventTypes.RECONCILIATION_CONFIRMED, data));
    }

    private void requireSimulator() {
        if (!settings.simulator()) {
            throw new BusinessRuleException("OMNIABRAIN_NOT_SIMULATOR", "The OmniaBrain simulator is not active");
        }
    }

    private static OmniaBrainViews.Simulation result(InboundWebhookService.Result result) {
        return new OmniaBrainViews.Simulation(result.status().name(), result.outcome());
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException("OMNIABRAIN_INVALID_FILTER", "Unknown filter " + value);
        }
    }
}
