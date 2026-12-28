package ai.motoria.messaging.integration;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-whatsapp-asistente D2: only a body signed with the app secret is trusted. */
class WebhookSignatureTest {

    private static final byte[] BODY = "{\"object\":\"whatsapp_business_account\"}".getBytes(StandardCharsets.UTF_8);

    @Test
    void aBodySignedWithTheAppSecretIsValid() {
        String header = WebhookSignature.sign("secret", BODY);
        assertTrue(header.startsWith("sha256="));
        assertTrue(WebhookSignature.valid("secret", BODY, header));
        assertTrue(WebhookSignature.valid("secret", BODY, header.toUpperCase().replace("SHA256=", "sha256=")));
    }

    @Test
    void anotherSecretATamperedBodyOrABadHeaderAreRejected() {
        String header = WebhookSignature.sign("secret", BODY);
        assertFalse(WebhookSignature.valid("other", BODY, header));
        assertFalse(WebhookSignature.valid("secret", "{}".getBytes(StandardCharsets.UTF_8), header));
        assertFalse(WebhookSignature.valid("secret", BODY, header.substring("sha256=".length())));
        assertFalse(WebhookSignature.valid("secret", BODY, "sha256=zz"));
        assertFalse(WebhookSignature.valid("secret", BODY, null));
    }

    @Test
    void withoutAnAppSecretNothingIsAccepted() {
        assertFalse(WebhookSignature.valid("", BODY, WebhookSignature.sign("x", BODY)));
        assertFalse(WebhookSignature.valid(null, BODY, "sha256=00"));
    }

    @Test
    void theVerifyTokenMustMatchExactly() {
        assertTrue(WebhookSignature.sameToken("token-1", "token-1"));
        assertFalse(WebhookSignature.sameToken("token-1", "token-2"));
        assertFalse(WebhookSignature.sameToken("", ""));
        assertFalse(WebhookSignature.sameToken(null, null));
        assertEquals(false, WebhookSignature.sameToken("token-1", null));
    }
}
