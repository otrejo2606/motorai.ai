package ai.motoria.listing.service;

import ai.motoria.common.exception.BusinessRuleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AvailabilityTokensTest {

    AvailabilityTokens tokens;

    @BeforeEach
    void setUp() {
        tokens = new AvailabilityTokens();
        tokens.secret = Optional.of("a-test-secret-that-is-long-enough-123456");
        tokens.validity = Duration.ofDays(21);
        tokens.init();
    }

    @Test
    void verifiesItsOwnTokens() {
        UUID listing = UUID.randomUUID();
        Instant now = Instant.parse("2026-12-01T00:00:00Z");
        String token = tokens.issue(listing, AvailabilityTokens.Action.SOLD, now);
        AvailabilityTokens.Claims claims = tokens.verify(token, now.plus(Duration.ofDays(1)));
        assertEquals(listing, claims.listingId());
        assertEquals(AvailabilityTokens.Action.SOLD, claims.action());
    }

    @Test
    void rejectsTamperedAndExpiredTokens() {
        UUID listing = UUID.randomUUID();
        Instant now = Instant.parse("2026-12-01T00:00:00Z");
        String token = tokens.issue(listing, AvailabilityTokens.Action.CONFIRM, now);
        String tampered = token.replace(".CONFIRM.", ".SOLD.");
        assertEquals("AVAILABILITY_TOKEN_INVALID",
                assertThrows(BusinessRuleException.class, () -> tokens.verify(tampered, now)).getCode());
        assertEquals("AVAILABILITY_TOKEN_EXPIRED", assertThrows(BusinessRuleException.class,
                () -> tokens.verify(token, now.plus(Duration.ofDays(22)))).getCode());
        assertThrows(BusinessRuleException.class, () -> tokens.verify("nonsense", now));
    }
}
