package ai.motoria.highend.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.highend.dto.HighEndRequests;
import ai.motoria.highend.dto.HighEndViews;
import ai.motoria.highend.exception.HighEndErrorCodes;
import ai.motoria.highend.service.AdvisorService;
import ai.motoria.highend.service.HighEndListingService;
import ai.motoria.highend.service.ReservationService;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Public side of «Gama alta y colección» (add-gama-alta-coleccion): conditions, card labels, the premium and
 * collection sections of a listing, and the buyer's actions (advisor, price, contact, deposit).
 */
@Path("/high-end")
@Produces(MediaType.APPLICATION_JSON)
public class HighEndResource {

    @Inject
    HighEndListingService listingService;

    @Inject
    AdvisorService advisorService;

    @Inject
    ReservationService reservationService;

    @Inject
    CurrentUser currentUser;

    @GET
    @Path("/terms")
    @PermitAll
    public HighEndViews.Terms terms() {
        return listingService.terms();
    }

    /** {@code ids}: listing ids separated by commas (at most 60). */
    @GET
    @Path("/badges")
    @PermitAll
    public List<HighEndViews.Badge> badges(@QueryParam("ids") String ids) {
        return listingService.badges(parseIds(ids));
    }

    @GET
    @Path("/listings/{listingId}")
    @PermitAll
    public HighEndViews.Detail detail(@PathParam("listingId") UUID listingId) {
        return listingService.detail(listingId, currentUser.optionalId(), currentUser.isBackoffice());
    }

    @Audited
    @POST
    @Path("/listings/{listingId}/advisor")
    @Consumes(MediaType.APPLICATION_JSON)
    @Authenticated
    public Response ask(@PathParam("listingId") UUID listingId, @Valid @NotNull HighEndRequests.Ask request) {
        return Response.status(Response.Status.CREATED)
                .entity(advisorService.ask(currentUser.id(), listingId, request)).build();
    }

    @Audited
    @POST
    @Path("/listings/{listingId}/contact")
    @Authenticated
    public HighEndViews.ContactUrl contact(@PathParam("listingId") UUID listingId) {
        return advisorService.contact(currentUser.id(), listingId);
    }

    @Audited
    @POST
    @Path("/listings/{listingId}/reservation")
    @Authenticated
    public Response reserve(@PathParam("listingId") UUID listingId) {
        return Response.status(Response.Status.CREATED)
                .entity(reservationService.reserve(currentUser.id(), listingId)).build();
    }

    @GET
    @Path("/reservations/mine")
    @Authenticated
    public List<HighEndViews.Reservation> myReservations() {
        return reservationService.mine(currentUser.id());
    }

    static List<UUID> parseIds(String raw) {
        List<UUID> ids = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return ids;
        }
        for (String part : raw.split(",")) {
            if (part.isBlank()) {
                continue;
            }
            try {
                ids.add(UUID.fromString(part.strip()));
            } catch (IllegalArgumentException exception) {
                throw new InvalidRequestException(HighEndErrorCodes.HIGH_END_INVALID, "ids are listing ids");
            }
            if (ids.size() > 60) {
                throw new InvalidRequestException(HighEndErrorCodes.HIGH_END_INVALID, "At most 60 ids");
            }
        }
        return ids;
    }
}
