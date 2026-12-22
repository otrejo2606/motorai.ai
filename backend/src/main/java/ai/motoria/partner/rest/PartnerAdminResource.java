package ai.motoria.partner.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.partner.domain.PartnerStatus;
import ai.motoria.partner.dto.AddOperatorRequest;
import ai.motoria.partner.dto.ApprovePartnerRequest;
import ai.motoria.partner.dto.PartnerDetailResponse;
import ai.motoria.partner.dto.PartnerProfileRequest;
import ai.motoria.partner.dto.PartnerResponse;
import ai.motoria.partner.dto.SuspendPartnerRequest;
import ai.motoria.partner.service.PartnerAdminService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.UUID;

/**
 * Administration of the partner network; ADMIN only (red-aliados "Registro y habilitacion").
 */
@Path("/admin/partners")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("ADMIN")
public class PartnerAdminResource {

    @Inject
    PartnerAdminService partnerAdminService;

    @GET
    public PageResponse<PartnerResponse> list(@QueryParam("status") PartnerStatus status,
                                              @QueryParam("page") @DefaultValue("0") int page,
                                              @QueryParam("size") @DefaultValue("20") int size) {
        return partnerAdminService.list(status, page, size);
    }

    @GET
    @Path("/{partnerId}")
    public PartnerDetailResponse detail(@PathParam("partnerId") UUID partnerId) {
        return partnerAdminService.detail(partnerId);
    }

    @Audited
    @PUT
    @Path("/{partnerId}")
    public PartnerDetailResponse update(@PathParam("partnerId") UUID partnerId, @Valid PartnerProfileRequest request) {
        return partnerAdminService.update(partnerId, request);
    }

    @Audited
    @POST
    @Path("/{partnerId}/approve")
    public PartnerDetailResponse approve(@PathParam("partnerId") UUID partnerId, @Valid ApprovePartnerRequest request) {
        return partnerAdminService.approve(partnerId, request);
    }

    @Audited
    @POST
    @Path("/{partnerId}/suspend")
    public PartnerDetailResponse suspend(@PathParam("partnerId") UUID partnerId, @Valid SuspendPartnerRequest request) {
        return partnerAdminService.suspend(partnerId, request.reason().trim());
    }

    @Audited
    @POST
    @Path("/{partnerId}/reactivate")
    public PartnerDetailResponse reactivate(@PathParam("partnerId") UUID partnerId) {
        return partnerAdminService.reactivate(partnerId);
    }

    @Audited
    @POST
    @Path("/{partnerId}/operators")
    public PartnerDetailResponse addOperator(@PathParam("partnerId") UUID partnerId, @Valid AddOperatorRequest request) {
        return partnerAdminService.addOperator(partnerId, request.userId());
    }

    @Audited
    @DELETE
    @Path("/{partnerId}/operators/{userId}")
    public PartnerDetailResponse removeOperator(@PathParam("partnerId") UUID partnerId, @PathParam("userId") UUID userId) {
        return partnerAdminService.removeOperator(partnerId, userId);
    }
}
