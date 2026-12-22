package ai.motoria.parts.rest;

import ai.motoria.parts.domain.OrderStatus;
import ai.motoria.parts.dto.PartsRequests;
import ai.motoria.parts.dto.PartsViews;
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
 * Panel of a partner store (role STORE, add-marketplace-accesorios): its data and payment options, its products
 * (create, edit, pause, photos, import by CSV), its orders (confirm stock, reject, mark delivered, cancel, resolve a
 * return), its pending account and its settlements.
 */
@Path("/store-portal")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed("STORE")
public class StorePortalResource {

    @Inject
    StoreService storeService;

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
    @Path("/me")
    public PartsViews.Store me() {
        return storeService.myStore();
    }

    @PUT
    @Path("/me")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Store update(@Valid @NotNull PartsRequests.StoreSettings request) {
        return storeService.updateMine(request);
    }

    @GET
    @Path("/brands")
    public List<PartsViews.Brand> brands() {
        return brandService.active();
    }

    @GET
    @Path("/offers")
    public List<PartsViews.Offer> offers() {
        return offerService.mine();
    }

    @POST
    @Path("/offers")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Offer create(@Valid @NotNull PartsRequests.SaveOffer request) {
        return offerService.create(request);
    }

    @PUT
    @Path("/offers/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Offer update(@PathParam("id") UUID id, @Valid @NotNull PartsRequests.SaveOffer request) {
        return offerService.update(id, request);
    }

    @POST
    @Path("/offers/{id}/pause")
    public PartsViews.Offer pause(@PathParam("id") UUID id) {
        return offerService.pause(id, true);
    }

    @POST
    @Path("/offers/{id}/activate")
    public PartsViews.Offer activate(@PathParam("id") UUID id) {
        return offerService.pause(id, false);
    }

    @POST
    @Path("/offers/import")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.ImportResult importOffers(@Valid @NotNull PartsRequests.ImportOffers request) {
        return offerService.importCsv(request);
    }

    @POST
    @Path("/photos")
    @Consumes(MediaType.APPLICATION_JSON)
    public java.util.Map<String, String> photo(@Valid @NotNull PartsRequests.Logo request) {
        return java.util.Map.of("url", offerService.uploadPhoto(request));
    }

    @GET
    @Path("/categories")
    public List<PartsViews.Category> categories() {
        return categoryService.list(false);
    }

    @GET
    @Path("/orders")
    public List<PartsViews.Order> orders(@QueryParam("status") OrderStatus status) {
        return orderService.storeOrders(status);
    }

    @POST
    @Path("/orders/{id}/confirm")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Order confirm(@PathParam("id") UUID id, @Valid PartsRequests.Note request) {
        return orderService.storeAction(id, "confirm", request == null ? null : request.note(), null);
    }

    @POST
    @Path("/orders/{id}/reject")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Order reject(@PathParam("id") UUID id, @Valid @NotNull PartsRequests.Reason request) {
        return orderService.storeAction(id, "reject", request.reason(), null);
    }

    @POST
    @Path("/orders/{id}/deliver")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Order deliver(@PathParam("id") UUID id, @Valid PartsRequests.Note request) {
        return orderService.storeAction(id, "deliver", request == null ? null : request.note(), null);
    }

    @POST
    @Path("/orders/{id}/cancel")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Order cancel(@PathParam("id") UUID id, @Valid @NotNull PartsRequests.Reason request) {
        return orderService.storeAction(id, "cancel", request.reason(), null);
    }

    @POST
    @Path("/orders/{id}/return")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Order resolveReturn(@PathParam("id") UUID id,
                                          @Valid @NotNull PartsRequests.ResolveReturn request) {
        return orderService.storeAction(id, "return", request.note(), request.accept());
    }

    @GET
    @Path("/account/pending")
    public PartsViews.Pending pending() {
        return settlementService.myPending();
    }

    @GET
    @Path("/settlements")
    public List<PartsViews.Settlement> settlements() {
        return settlementService.mine();
    }

    @GET
    @Path("/settlements/{id}")
    public PartsViews.Settlement settlement(@PathParam("id") UUID id) {
        return settlementService.myDetail(id);
    }

    @GET
    @Path("/settlements/{id}/csv")
    @Produces("text/csv")
    public Response settlementCsv(@PathParam("id") UUID id) {
        return csv(settlementService.myCsv(id), id);
    }

    static Response csv(String body, UUID id) {
        return Response.ok(body, "text/csv; charset=UTF-8")
                .header("Content-Disposition", "attachment; filename=\"liquidacion-tienda-" + id + ".csv\"").build();
    }
}
