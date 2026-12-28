package ai.motoria.common.security;

import io.quarkus.vertx.http.runtime.filters.Filters;
import io.vertx.core.http.HttpHeaders;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

import java.time.Instant;
import java.util.Locale;

/**
 * Rejects any request whose path carries a matrix parameter ({@code ;}, raw or as {@code %3B}) with 400 before
 * routing, authentication and every other filter (security audit S1). The REST layer drops {@code ;x} from a path
 * segment before it matches the resource, so {@code /backoffice;x/...} reaches the same endpoint as
 * {@code /backoffice/...} while a proxy rule written for the plain path (the office IP list of the backoffice API in
 * Caddy) does not see it. No endpoint of Motoria uses matrix parameters; the query string is not inspected.
 */
@ApplicationScoped
public class MatrixParameterFilter {

    static final String CODE = "INVALID_PATH";
    /** Runs before the other Vert.x filters (a higher priority is invoked first). */
    private static final int PRIORITY = 10_000;

    void register(@Observes Filters filters) {
        filters.register(MatrixParameterFilter::handle, PRIORITY);
    }

    static void handle(RoutingContext context) {
        if (!hasMatrixParameter(context.request().path())) {
            context.next();
            return;
        }
        context.response()
                .setStatusCode(400)
                .putHeader(HttpHeaders.CONTENT_TYPE, "application/json")
                .putHeader("X-Content-Type-Options", "nosniff")
                .end("{\"code\":\"" + CODE + "\",\"message\":\"The path is not valid\",\"timestamp\":\""
                        + Instant.now() + "\"}");
    }

    /**
     * @param rawPath path as it came on the request line, not decoded and without the query string
     */
    static boolean hasMatrixParameter(String rawPath) {
        if (rawPath == null) {
            return false;
        }
        return rawPath.indexOf(';') >= 0 || rawPath.toLowerCase(Locale.ROOT).contains("%3b");
    }
}
