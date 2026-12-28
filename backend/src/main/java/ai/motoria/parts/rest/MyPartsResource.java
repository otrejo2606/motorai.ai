package ai.motoria.parts.rest;

import ai.motoria.parts.dto.PartsRequests;
import ai.motoria.parts.dto.PartsViews;
import ai.motoria.parts.service.OrderService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/**
 * The buyer's orders of the marketplace (add-marketplace-accesorios): check out the cart of one store (online payment
 * through the payment module, or at the store when it allows it), «Mis pedidos», cancel before the store confirms and
 * ask for a return within the window.
 */
@Path("/me/parts/orders")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class MyPartsResource {

    @Inject
    OrderService orderService;

    @GET
    public List<PartsViews.Order> mine() {
        return orderService.mine();
    }

    @GET
    @Path("/{id}")
    public PartsViews.Order one(@PathParam("id") UUID id) {
        return orderService.mineOne(id);
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Order place(@Valid @NotNull PartsRequests.PlaceOrder request) {
        return orderService.place(request);
    }

    /** add-accesorios-compatibles: several stores at once, one order each and one charge for all (kits). */
    @POST
    @Path("/purchase")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Purchase purchase(@Valid @NotNull PartsRequests.PlacePurchase request) {
        return orderService.placePurchase(request);
    }

    @POST
    @Path("/{id}/cancel")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Order cancel(@PathParam("id") UUID id, @Valid PartsRequests.Cancel request) {
        return orderService.cancelMine(id, request == null ? null : request.reason());
    }

    @POST
    @Path("/{id}/return")
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Order requestReturn(@PathParam("id") UUID id, @Valid @NotNull PartsRequests.Reason request) {
        return orderService.requestReturn(id, request.reason());
    }
}
