package ai.motoria.common.security;

import ai.motoria.common.exception.ErrorResponse;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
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
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.time.Duration;
import java.time.Instant;

@Provider
@Priority(Priorities.AUTHORIZATION)
public class RateLimitingFilter implements ContainerRequestFilter {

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

        ValueCommands<String, Long> values = redisDataSource.value(Long.class);
        KeyCommands<String> keys = redisDataSource.key();
        long current = values.incr(key);
        if (current == 1L) {
            keys.expire(key, Duration.ofMinutes(1));
        }

        if (current > requestsPerMinute) {
            requestContext.abortWith(Response.status(Response.Status.TOO_MANY_REQUESTS)
                    .type(MediaType.APPLICATION_JSON)
                    .entity(new ErrorResponse("RATE_LIMIT_EXCEEDED", "Too many requests", Instant.now()))
                    .build());
        }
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
        if (routingContextInstance.isResolvable() && routingContextInstance.get().request().remoteAddress() != null) {
            return routingContextInstance.get().request().remoteAddress().hostAddress();
        }
        return "unknown-client";
    }
}