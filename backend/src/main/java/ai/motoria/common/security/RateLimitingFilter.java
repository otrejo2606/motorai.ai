package ai.motoria.common.security;

import ai.motoria.common.exception.ErrorResponse;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.value.SetArgs;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.vertx.ext.web.RoutingContext;
import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.ConfigProvider;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

@Provider
@Priority(Priorities.AUTHORIZATION)
public class RateLimitingFilter implements ContainerRequestFilter {

    static final String DAILY_QUOTA_EXCEEDED = "DAILY_QUOTA_EXCEEDED";
    static final Duration MINUTE_WINDOW = Duration.ofMinutes(1);
    /** A day plus margin: the key carries the date, the TTL only cleans it up. */
    static final Duration DAILY_WINDOW = Duration.ofHours(26);

    @Inject
    RedisDataSource redisDataSource;

    @Inject
    JsonWebToken jwt;

    @Inject
    Instance<RoutingContext> routingContextInstance;

    @Context
    ResourceInfo resourceInfo;

    @ConfigProperty(name = "motoria.rate-limit.requests-per-minute", defaultValue = "100")
    int requestsPerMinute;

    @ConfigProperty(name = "motoria.rate-limit.daily.zone", defaultValue = "America/Costa_Rica")
    String dailyZone = "America/Costa_Rica";

    Clock clock = Clock.systemUTC();

    @Override
    public void filter(ContainerRequestContext requestContext) {
        String path = normalizePath(requestContext.getUriInfo().getPath());
        // The WhatsApp webhook is called by Meta from a few IPs and is authenticated by its HMAC signature.
        if (path.startsWith("/q/health") || path.startsWith("/q/metrics") || path.startsWith("/whatsapp/webhook")
                || path.startsWith("/integrations/omniabrain/webhook")) {
            return;
        }

        String discriminator = resolveClientDiscriminator(requestContext);
        // One counter per endpoint (resource class and method), not per concrete path: varying a path parameter such
        // as /catalog/makes/{makeCode}/models must not open a fresh counter (OWASP A04).
        String key = "ratelimit:" + discriminator + ":" + endpoint();
        if (count(key, MINUTE_WINDOW) > requestsPerMinute) {
            requestContext.abortWith(tooMany("RATE_LIMIT_EXCEEDED", "Too many requests"));
            return;
        }

        DailyQuota quota = dailyQuota();
        if (quota != null) {
            int limit = dailyLimit(quota);
            if (limit > 0) {
                String day = LocalDate.now(clock.withZone(ZoneId.of(dailyZone))).toString();
                String quotaKey = "quota:" + quota.value() + ":" + discriminator + ":" + day;
                if (count(quotaKey, DAILY_WINDOW) > limit) {
                    requestContext.abortWith(tooMany(DAILY_QUOTA_EXCEEDED,
                            "The daily limit for this action was reached; try again tomorrow"));
                }
            }
        }
    }

    /**
     * Atomic fixed window: SET key 0 EX ttl NX creates the counter with its expiry in one command, then INCR counts.
     * The old INCR-then-EXPIRE left a counter without expiry (a permanent block) if EXPIRE never ran.
     */
    long count(String key, Duration window) {
        ValueCommands<String, Long> values = redisDataSource.value(Long.class);
        values.set(key, 0L, new SetArgs().nx().ex(window));
        return values.incr(key);
    }

    private static Response tooMany(String code, String message) {
        return Response.status(Response.Status.TOO_MANY_REQUESTS)
                .type(MediaType.APPLICATION_JSON)
                .entity(new ErrorResponse(code, message, Instant.now()))
                .build();
    }

    private DailyQuota dailyQuota() {
        Method method = resourceInfo != null ? resourceInfo.getResourceMethod() : null;
        return method != null ? method.getAnnotation(DailyQuota.class) : null;
    }

    static int dailyLimit(DailyQuota quota) {
        Config config = ConfigProvider.getConfig();
        return config.getOptionalValue("motoria.rate-limit.daily." + quota.value(), Integer.class)
                .orElse(quota.defaultLimit());
    }

    private String normalizePath(String path) {
        return path.startsWith("/") ? path : "/" + path;
    }

    private String endpoint() {
        if (resourceInfo != null && resourceInfo.getResourceClass() != null && resourceInfo.getResourceMethod() != null) {
            return resourceInfo.getResourceClass().getSimpleName() + "#" + resourceInfo.getResourceMethod().getName();
        }
        return "unmatched";
    }

    /**
     * The subject of the token, or the address of the client. The address is the one Vert.x resolved: it honours
     * X-Forwarded-For and Forwarded only when the request comes from a trusted proxy
     * ({@code quarkus.http.proxy.trusted-proxies}), so a client cannot pick its own counter by sending those headers.
     */
    private String resolveClientDiscriminator(ContainerRequestContext requestContext) {
        String subject = jwt != null ? jwt.getSubject() : null;
        if (subject != null && !subject.isBlank()) {
            return subject;
        }
        if (routingContextInstance != null && routingContextInstance.isResolvable()
                && routingContextInstance.get().request().remoteAddress() != null) {
            return routingContextInstance.get().request().remoteAddress().hostAddress();
        }
        return "unknown-client";
    }
}
