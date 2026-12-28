package ai.motoria.common.security;

import ai.motoria.common.exception.ErrorResponse;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.value.SetArgs;
import io.quarkus.redis.datasource.value.ValueCommands;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RateLimitingFilterTest {

    static class Endpoints {
        public void plain() {
        }

        @DailyQuota(value = "test-quota", defaultLimit = 2)
        public void expensive() {
        }
    }

    RateLimitingFilter filter;
    ValueCommands<String, Long> values;
    ResourceInfo resourceInfo;
    ContainerRequestContext request;
    final Map<String, Long> counters = new HashMap<>();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        filter = new RateLimitingFilter();
        RedisDataSource redis = mock(RedisDataSource.class);
        values = mock(ValueCommands.class);
        when(redis.value(Long.class)).thenReturn(values);
        when(values.incr(anyString())).thenAnswer(call -> counters.merge(call.getArgument(0), 1L, Long::sum));
        filter.redisDataSource = redis;
        JsonWebToken jwt = mock(JsonWebToken.class);
        when(jwt.getSubject()).thenReturn("user-1");
        filter.jwt = jwt;
        filter.requestsPerMinute = 100;
        filter.clock = Clock.fixed(Instant.parse("2026-12-22T12:00:00Z"), ZoneOffset.UTC);
        resourceInfo = mock(ResourceInfo.class);
        filter.resourceInfo = resourceInfo;
        request = mock(ContainerRequestContext.class);
        UriInfo uriInfo = mock(UriInfo.class);
        when(uriInfo.getPath()).thenReturn("/pricing/recommendations");
        when(request.getUriInfo()).thenReturn(uriInfo);
    }

    private void on(String method) throws NoSuchMethodException {
        when(resourceInfo.getResourceClass()).thenAnswer(call -> Endpoints.class);
        when(resourceInfo.getResourceMethod()).thenReturn(Endpoints.class.getMethod(method));
    }

    @Test
    void counterIsCreatedWithItsExpiryBeforeIncrementing() throws Exception {
        on("plain");
        filter.filter(request);
        InOrder order = inOrder(values);
        ArgumentCaptor<SetArgs> args = ArgumentCaptor.forClass(SetArgs.class);
        order.verify(values).set(eq("ratelimit:user-1:Endpoints#plain"), eq(0L), args.capture());
        order.verify(values).incr("ratelimit:user-1:Endpoints#plain");
        assertTrue(args.getValue().toArgs().toString().toUpperCase().contains("NX"));
        verify(request, never()).abortWith(any());
    }

    @Test
    void dailyQuotaPerUserAnswers429WithItsCode() throws Exception {
        on("expensive");
        filter.filter(request);
        filter.filter(request);
        verify(request, never()).abortWith(any());
        filter.filter(request);
        ArgumentCaptor<Response> response = ArgumentCaptor.forClass(Response.class);
        verify(request).abortWith(response.capture());
        assertEquals(429, response.getValue().getStatus());
        assertEquals("DAILY_QUOTA_EXCEEDED", ((ErrorResponse) response.getValue().getEntity()).code());
        assertTrue(counters.containsKey("quota:test-quota:user-1:2026-12-22"));
    }

    @Test
    void minuteLimitAnswers429() throws Exception {
        on("plain");
        filter.requestsPerMinute = 1;
        filter.filter(request);
        filter.filter(request);
        ArgumentCaptor<Response> response = ArgumentCaptor.forClass(Response.class);
        verify(request).abortWith(response.capture());
        assertEquals("RATE_LIMIT_EXCEEDED", ((ErrorResponse) response.getValue().getEntity()).code());
    }
}
