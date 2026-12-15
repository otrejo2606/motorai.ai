package ai.motoria.notification.rest;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.notification.dto.NotificationViews;
import ai.motoria.notification.service.NotificationInbox;
import io.quarkus.security.Authenticated;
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

import java.util.UUID;

/**
 * The inbox of the signed-in person (add-captacion-mercado D2): any role, only their own notifications.
 */
@Path("/me")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class NotificationResource {

    @Inject
    NotificationInbox inbox;

    @GET
    @Path("/notifications")
    public PageResponse<NotificationViews.Item> list(@QueryParam("unreadOnly") @DefaultValue("false") boolean unreadOnly,
                                                     @QueryParam("page") @DefaultValue("0") int page,
                                                     @QueryParam("size") @DefaultValue("20") int size) {
        return inbox.list(unreadOnly, page, size);
    }

    @GET
    @Path("/notifications/unread-count")
    public NotificationViews.UnreadCount unreadCount() {
        return inbox.unreadCount();
    }

    @POST
    @Path("/notifications/{notificationId}/read")
    public void markRead(@PathParam("notificationId") UUID notificationId) {
        inbox.markRead(notificationId);
    }

    @POST
    @Path("/notifications/read-all")
    public void markAllRead() {
        inbox.markAllRead();
    }

    @GET
    @Path("/notification-preferences")
    public NotificationViews.Preferences preferences() {
        return inbox.preferences();
    }

    @PUT
    @Path("/notification-preferences")
    @Consumes(MediaType.APPLICATION_JSON)
    public NotificationViews.Preferences updatePreferences(@Valid @NotNull NotificationViews.UpdatePreferences request) {
        return inbox.updatePreferences(Boolean.TRUE.equals(request.emailEnabled()));
    }
}
