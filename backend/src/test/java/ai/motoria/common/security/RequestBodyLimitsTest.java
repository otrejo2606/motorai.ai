package ai.motoria.common.security;

import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.http.HttpServerResponse;
import io.vertx.ext.web.RoutingContext;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RequestBodyLimitsTest {

    final RequestBodyLimits limits = new RequestBodyLimits();

    @Test
    void routesHaveTheirOwnLimits() {
        assertEquals(64 * 1024, limits.limitFor("/whatsapp/webhook"));
        assertEquals(64 * 1024, limits.limitFor("/integrations/omniabrain/webhook"));
        assertEquals(64 * 1024, limits.limitFor("/payments/webhooks/cybersource"));
        assertEquals(64 * 1024, limits.limitFor("/payments/returns/cybersource"));
        assertEquals(64 * 1024, limits.limitFor("/client-errors"));
        assertEquals(2 * 1024 * 1024, limits.limitFor("/listings"));
        assertEquals(2 * 1024 * 1024, limits.limitFor("/me/financial-profile"));
        assertEquals(12 * 1024 * 1024, limits.limitFor("/listings/1b2c/tive/preview"));
        assertEquals(8 * 1024 * 1024, limits.limitFor("/inspections/1b2c/obd-report"));
        assertEquals(20 * 1024 * 1024, limits.limitFor("/internal/social-videos/1b2c/video"));
        assertEquals(11 * 1024 * 1024, limits.limitFor("/backoffice/social-videos/1b2c/scenes/2/recording"));
    }

    private RoutingContext request(String path, String contentLength) {
        RoutingContext context = mock(RoutingContext.class);
        HttpServerRequest request = mock(HttpServerRequest.class);
        HttpServerResponse response = mock(HttpServerResponse.class);
        when(context.request()).thenReturn(request);
        when(context.response()).thenReturn(response);
        when(context.normalizedPath()).thenReturn(path);
        when(request.getHeader(any(CharSequence.class))).thenReturn(contentLength);
        when(response.setStatusCode(413)).thenReturn(response);
        when(response.putHeader(any(CharSequence.class), any(CharSequence.class))).thenReturn(response);
        return context;
    }

    @Test
    void webhookLargerThan64KbIsRejectedBeforeReadingIt() {
        RoutingContext context = request("/whatsapp/webhook", String.valueOf(64 * 1024 + 1));
        limits.check(context);
        verify(context.response()).setStatusCode(413);
        verify(context.response()).end(anyString());
        verify(context, never()).next();
    }

    @Test
    void smallBodiesAndBodiesWithoutLengthGoOn() {
        RoutingContext small = request("/whatsapp/webhook", "2048");
        limits.check(small);
        verify(small).next();
        RoutingContext chunked = request("/listings", null);
        limits.check(chunked);
        verify(chunked).next();
    }

    @Test
    void defaultLimitIsTwoMegabytes() {
        RoutingContext big = request("/listings", String.valueOf(3 * 1024 * 1024));
        limits.check(big);
        verify(big.response()).setStatusCode(413);
        RoutingContext tive = request("/listings/1b2c/tive", String.valueOf(10 * 1024 * 1024));
        limits.check(tive);
        verify(tive).next();
    }
}
