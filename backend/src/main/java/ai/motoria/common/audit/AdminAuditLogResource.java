package ai.motoria.common.audit;

import ai.motoria.common.dto.PageResponse;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

/** Audit trail of the sensitive actions (A09), read only and for ADMIN only. */
@Path("/admin/audit-log")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed("ADMIN")
public class AdminAuditLogResource {

    @Inject
    AuditLogQuery query;

    @GET
    public PageResponse<AuditLogQuery.Row> search(@QueryParam("actor") String actor, @QueryParam("action") String action,
                                                   @QueryParam("outcome") String outcome,
                                                   @QueryParam("page") @DefaultValue("0") int page,
                                                   @QueryParam("size") @DefaultValue("50") int size) {
        return query.search(actor, action, outcome, page, size);
    }
}
