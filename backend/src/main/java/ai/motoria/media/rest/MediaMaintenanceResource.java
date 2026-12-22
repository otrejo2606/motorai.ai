package ai.motoria.media.rest;

import ai.motoria.media.service.ServicePhotoSanitizer;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

/**
 * Maintenance of stored media, ADMIN only. Under /backoffice, so the proxy also restricts it to the office IPs.
 */
@Path("/backoffice/media")
@RolesAllowed("ADMIN")
@Produces(MediaType.APPLICATION_JSON)
public class MediaMaintenanceResource {

    @Inject
    ServicePhotoSanitizer servicePhotoSanitizer;

    /**
     * Re-encodes without EXIF/GPS the quote-request photos uploaded before security audit S2. Call it until
     * {@code remaining} is 0 (or equals the photos that failed); calling it again changes nothing.
     */
    @POST
    @Path("/service-photos/sanitize")
    public ServicePhotoSanitizer.Result sanitizeServicePhotos(@QueryParam("limit") @DefaultValue("50") int limit) {
        return servicePhotoSanitizer.sanitizePending(limit);
    }
}
