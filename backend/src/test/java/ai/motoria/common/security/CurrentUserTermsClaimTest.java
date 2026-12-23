package ai.motoria.common.security;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The {@code terms_accepted_at} claim of the access token: seconds since 1970, as Keycloak stores the acceptance.
 */
class CurrentUserTermsClaimTest {

    private static Optional<Instant> read(Object claim) {
        JsonWebToken jwt = mock(JsonWebToken.class);
        when(jwt.getClaim(CurrentUser.TERMS_ACCEPTED_AT_CLAIM)).thenReturn(claim);
        CurrentUser currentUser = new CurrentUser();
        currentUser.jwt = jwt;
        return currentUser.termsAcceptedAt();
    }

    @Test
    void aNumberOrItsTextIsTheAcceptanceDate() {
        Instant expected = Instant.ofEpochSecond(1_797_993_962L);
        assertEquals(Optional.of(expected), read(1_797_993_962L));
        assertEquals(Optional.of(expected), read("1797993962"));
        // The JSON value of a string claim prints with its quotes.
        assertEquals(Optional.of(expected), read(jakarta.json.Json.createValue("1797993962")));
        assertEquals(Optional.of(expected), read(jakarta.json.Json.createValue(1_797_993_962L)));
    }

    @Test
    void aMissingOrImplausibleClaimIsIgnored() {
        assertEquals(Optional.empty(), read(null));
        assertEquals(Optional.empty(), read(""));
        assertEquals(Optional.empty(), read("ayer"));
        assertEquals(Optional.empty(), read(0L));
        assertEquals(Optional.empty(), read(-5L));
        // A date in the future is not an acceptance that already happened.
        assertEquals(Optional.empty(), read(Instant.now().plusSeconds(86_400).getEpochSecond()));
        // Milliseconds instead of seconds would land thousands of years ahead.
        assertEquals(Optional.empty(), read(System.currentTimeMillis()));
    }
}
