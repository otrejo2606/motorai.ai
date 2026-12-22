package ai.motoria.parts.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.security.Roles;
import ai.motoria.parts.domain.OfferStatus;
import ai.motoria.parts.domain.OrderStatus;
import ai.motoria.parts.domain.StoreStatus;
import ai.motoria.parts.dto.PartsRequests;
import ai.motoria.parts.dto.PartsViews;
import ai.motoria.parts.exception.PartsErrorCodes;
import ai.motoria.parts.service.BrandService;
import ai.motoria.parts.service.OfferService;
import ai.motoria.parts.service.PartsSettlementService;
import ai.motoria.parts.service.CategoryService;
import ai.motoria.parts.service.OrderService;
import ai.motoria.parts.service.StoreService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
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
import jakarta.ws.rs.core.Response;

import java.util.List;
import java.util.UUID;

/**
 * Backoffice of «Accesorios y repuestos» (add-marketplace-accesorios): categories and their attributes, stores
 * (approve, suspend, commission per store and category, operators), products (moderate, sponsor), brands and logos,
 * orders (returns, refunds) and the settlements that pay the stores.
 */
@Path("/backoffice/parts")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"BACKOFFICE", "ADMIN"})
public class BackofficePartsResource {

    @Inject
    StoreService storeService;

    @Inject
    CurrentUser currentUser;

    @Inject
    OfferService offerService;

    @Inject
    BrandService brandService;

    @Inject
    OrderService orderService;

    @Inject
    CategoryService categoryService;

    @Inject
    PartsSettlementService settlementService;

    @GET
    @Path("/summary")
    public PartsViews.Summary summary() {
        return storeService.summary();
    }

    // ---------- stores ----------

    @GET
    @Path("/stores")
    public List<PartsViews.Store> stores(@QueryParam("status") StoreStatus status) {
        return storeService.list(status);
    }

    @GET
    @Path("/stores/{id}")
    public PartsViews.Store store(@PathParam("id") UUID id) {
        return storeService.detail(id);
    }

    @Audited
    @POST
    @Path("/stores/{id}/approve")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Store approve(@PathParam("id") UUID id, @Valid PartsRequests.ApproveStore request) {
        // The backoffice approves; only ADMIN sets a commission of its own for the store.
        if (request != null && request.commissionPct() != null && !currentUser.hasRole(Roles.ADMIN)) {
            throw new ForbiddenOperationException(PartsErrorCodes.PARTS_COMMISSION_ADMIN_ONLY,
                    "Only an administrator sets a commission");
        }
        return storeService.approve(id, request == null ? null : request.commissionPct());
    }

    @Audited
    @POST
    @Path("/stores/{id}/suspend")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Store suspend(@PathParam("id") UUID id, @Valid @NotNull PartsRequests.Reason request) {
        return storeService.suspend(id, request.reason());
    }

    @Audited
    @POST
    @Path("/stores/{id}/reactivate")
    public PartsViews.Store reactivate(@PathParam("id") UUID id) {
        return storeService.reactivate(id);
    }

    /** The commission is a money term of the contract with the store: ADMIN only. */
    @Audited
    @PUT
    @Path("/stores/{id}/commission")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public PartsViews.Store commission(@PathParam("id") UUID id, @Valid @NotNull PartsRequests.Commission request) {
        return storeService.changeCommission(id, request);
    }

    @Audited
    @POST
    @Path("/stores/{id}/operators")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Store addOperator(@PathParam("id") UUID id, @Valid @NotNull PartsRequests.AddOperator request) {
        return storeService.addOperator(id, request.email());
    }

    @Audited
    @DELETE
    @Path("/stores/{id}/operators")
    public PartsViews.Store removeOperator(@PathParam("id") UUID id, @QueryParam("email") String email) {
        return storeService.removeOperator(id, email == null ? "" : email);
    }

    @GET
    @Path("/stores/{id}/account/pending")
    public PartsViews.Pending pending(@PathParam("id") UUID id) {
        return settlementService.pending(id);
    }

    // ---------- offers ----------

    @GET
    @Path("/offers")
    public PageResponse<PartsViews.Offer> offers(@QueryParam("storeId") UUID storeId,
                                                 @QueryParam("status") OfferStatus status,
                                                 @QueryParam("sponsored") @DefaultValue("false") boolean sponsored,
                                                 @QueryParam("category") String category,
                                                 @QueryParam("page") @DefaultValue("0") int page,
                                                 @QueryParam("size") @DefaultValue("20") int size) {
        return offerService.search(storeId, status, sponsored, category == null || category.isBlank() ? null
                : category, page, size);
    }

    @Audited
    @POST
    @Path("/offers/{id}/block")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Offer block(@PathParam("id") UUID id, @Valid @NotNull PartsRequests.Reason request) {
        return offerService.block(id, request.reason());
    }

    @Audited
    @POST
    @Path("/offers/{id}/unblock")
    public PartsViews.Offer unblock(@PathParam("id") UUID id) {
        return offerService.unblock(id);
    }

    @Audited
    @PUT
    @Path("/offers/{id}/sponsorship")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Offer sponsor(@PathParam("id") UUID id, @Valid @NotNull PartsRequests.Sponsor request) {
        return offerService.sponsor(id, request);
    }

    @Audited
    @DELETE
    @Path("/offers/{id}/sponsorship")
    public PartsViews.Offer endSponsorship(@PathParam("id") UUID id) {
        return offerService.endSponsorship(id);
    }

    // ---------- brands ----------

    @GET
    @Path("/brands")
    public List<PartsViews.Brand> brands() {
        return brandService.all();
    }

    @Audited
    @POST
    @Path("/brands")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Brand createBrand(@Valid @NotNull PartsRequests.SaveBrand request) {
        return brandService.create(request);
    }

    @Audited
    @PUT
    @Path("/brands/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Brand updateBrand(@PathParam("id") UUID id, @Valid @NotNull PartsRequests.SaveBrand request) {
        return brandService.update(id, request);
    }

    @Audited
    @POST
    @Path("/brands/{id}/logo")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Brand uploadLogo(@PathParam("id") UUID id, @Valid @NotNull PartsRequests.Logo request) {
        return brandService.uploadLogo(id, request);
    }

    @Audited
    @PUT
    @Path("/brands/{id}/logo")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Brand switchLogo(@PathParam("id") UUID id, @NotNull PartsRequests.LogoSwitch request) {
        return brandService.switchLogo(id, request.enabled());
    }

    // ---------- categories ----------

    @GET
    @Path("/categories")
    public List<PartsViews.Category> categories() {
        return categoryService.list(true);
    }

    @Audited
    @POST
    @Path("/categories")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Category createCategory(@Valid @NotNull PartsRequests.SaveCategory request) {
        return categoryService.create(request);
    }

    @Audited
    @PUT
    @Path("/categories/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Category updateCategory(@PathParam("id") UUID id,
                                              @Valid @NotNull PartsRequests.SaveCategory request) {
        return categoryService.update(id, request);
    }

    // ---------- orders ----------

    @GET
    @Path("/orders")
    public PageResponse<PartsViews.Order> orders(@QueryParam("storeId") UUID storeId,
                                                 @QueryParam("status") OrderStatus status,
                                                 @QueryParam("page") @DefaultValue("0") int page,
                                                 @QueryParam("size") @DefaultValue("20") int size) {
        return orderService.search(storeId, status, page, size);
    }

    @Audited
    @POST
    @Path("/orders/{id}/return")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Order resolveReturn(@PathParam("id") UUID id,
                                          @Valid @NotNull PartsRequests.ResolveReturn request) {
        return orderService.adminAction(id, "return", request.note(), request.accept());
    }

    /** Refund of a completed order (claim or warranty case): reversed in the store's next settlement. */
    @Audited
    @POST
    @Path("/orders/{id}/refund")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public PartsViews.Order refund(@PathParam("id") UUID id, @Valid @NotNull PartsRequests.Reason request) {
        return orderService.adminAction(id, "refund", request.reason(), null);
    }

    // ---------- settlements ----------

    @GET
    @Path("/settlements")
    public List<PartsViews.Settlement> settlements(@QueryParam("period") String period,
                                                   @QueryParam("storeId") UUID storeId) {
        return settlementService.list(period == null || period.isBlank() ? null : period, storeId);
    }

    @Audited
    @POST
    @Path("/settlements")
    @Consumes(MediaType.WILDCARD)
    public List<PartsViews.Settlement> generate(@QueryParam("period") String period) {
        return settlementService.generateNow(period);
    }

    @GET
    @Path("/settlements/{id}")
    public PartsViews.Settlement settlement(@PathParam("id") UUID id) {
        return settlementService.detail(id);
    }

    @GET
    @Path("/settlements/{id}/csv")
    @Produces("text/csv")
    public Response settlementCsv(@PathParam("id") UUID id) {
        return StorePortalResource.csv(settlementService.csv(id), id);
    }

    /**
     * Registers the bank transfer that pays the store, or, for a settlement with a negative net (RECEIVABLE), the
     * transfer by which the store paid what it owes (COLLECTED). Only ADMIN: it records a movement of money (B2).
     */
    @Audited
    @POST
    @Path("/settlements/{id}/paid")
    @RolesAllowed("ADMIN")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Settlement markPaid(@PathParam("id") UUID id, @Valid @NotNull PartsRequests.MarkPaid request) {
        return settlementService.markPaid(id, request);
    }
}
