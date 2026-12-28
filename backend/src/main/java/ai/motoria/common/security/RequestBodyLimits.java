package ai.motoria.common.security;

import io.vertx.core.http.HttpHeaders;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Size limit of the request body per route, checked on the declared Content-Length BEFORE the body is read (413
 * MEDIA_TOO_LARGE). Quarkus has a single {@code quarkus.http.limits.max-body-size}: it stays at the largest real
 * upload (the rendered videos of the video worker) and bounds bodies without Content-Length (chunked); this filter
 * gives every other route the small default limit.
 * <ul>
 *   <li>Webhooks and the browser return of payments: 64 KB ({@code motoria.http.body-limit.webhook}).</li>
 *   <li>Direct uploads through the API (base64 or raw body): the routes in {@link #UPLOADS}, each with its own
 *   limit (file limit of its module plus the base64 and JSON overhead).</li>
 *   <li>Everything else: 2 MB ({@code motoria.http.body-limit.default}).</li>
 * </ul>
 * Photos and documents of listings, identity and notaries do not pass here: they go to S3 with presigned URLs.
 */
@ApplicationScoped
public class RequestBodyLimits {

    static final long KB = 1024;
    static final long MB = 1024 * KB;

    record Rule(Pattern path, long maxBytes) {
    }

    static final List<Pattern> WEBHOOKS = List.of(
            Pattern.compile("/whatsapp/webhook/?"),
            Pattern.compile("/integrations/omniabrain/webhook(/.*)?"),
            Pattern.compile("/payments/webhooks/[^/]+/?"),
            Pattern.compile("/payments/returns/[^/]+/?"),
            // Not a webhook, same small limit: error reports of the browser applications (public endpoint).
            Pattern.compile("/client-errors/?"));

    static final List<Rule> UPLOADS = List.of(
            // Rendered video (18 MB) and cover from the video worker (internal network only).
            new Rule(Pattern.compile("/internal/social-videos/.*"), 20 * MB),
            // Recorded voice of a scene (5 MB) or overdub of the whole video (10 MB).
            new Rule(Pattern.compile("/backoffice/social-videos/[^/]+/(scenes/[^/]+/recording|overdub)/?"), 11 * MB),
            // TIVE card: file up to 8 MB in base64 (motoria.inspection.tive.max-file-bytes).
            new Rule(Pattern.compile("/listings/[^/]+/tive(/preview)?/?"), 12 * MB),
            // Scanner (OBD) report: file up to 5 MB in base64 (motoria.inspection.obd.max-file-bytes).
            new Rule(Pattern.compile("/inspections/[^/]+/obd-report(/preview)?/?"), 8 * MB),
            // Brand logos and product photos of the parts marketplace (base64 up to 8 MB).
            new Rule(Pattern.compile("/backoffice/parts/brands/[^/]+/logo/?"), 9 * MB),
            new Rule(Pattern.compile("/store-portal/photos/?"), 9 * MB),
            // CSV of catalog versions (2 MB of text).
            new Rule(Pattern.compile("/admin/catalog/versions/import/?"), 3 * MB));

    @ConfigProperty(name = "motoria.http.body-limit.default", defaultValue = "2097152")
    long defaultMaxBytes = 2 * MB;

    @ConfigProperty(name = "motoria.http.body-limit.webhook", defaultValue = "65536")
    long webhookMaxBytes = 64 * KB;

    void install(@Observes Router router) {
        router.route().order(-1000).handler(this::check);
    }

    void check(RoutingContext context) {
        String declared = context.request().getHeader(HttpHeaders.CONTENT_LENGTH);
        if (declared != null) {
            long length;
            try {
                length = Long.parseLong(declared.trim());
            } catch (NumberFormatException e) {
                length = Long.MAX_VALUE;
            }
            if (length > limitFor(context.normalizedPath())) {
                context.response().setStatusCode(413)
                        .putHeader(HttpHeaders.CONTENT_TYPE, "application/json")
                        .putHeader(HttpHeaders.CONNECTION, "close")
                        .end("{\"code\":\"MEDIA_TOO_LARGE\",\"message\":\"The request body is larger than allowed\","
                                + "\"timestamp\":\"" + Instant.now() + "\"}");
                return;
            }
        }
        context.next();
    }

    long limitFor(String path) {
        String normalized = path == null ? "/" : path;
        for (Pattern webhook : WEBHOOKS) {
            if (webhook.matcher(normalized).matches()) {
                return webhookMaxBytes;
            }
        }
        for (Rule rule : UPLOADS) {
            if (rule.path().matcher(normalized).matches()) {
                return rule.maxBytes();
            }
        }
        return defaultMaxBytes;
    }
}
