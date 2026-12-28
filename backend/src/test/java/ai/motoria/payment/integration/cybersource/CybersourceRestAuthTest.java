package ai.motoria.payment.integration.cybersource;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static ai.motoria.payment.integration.cybersource.CybersourceFixtures.REST_SECRET;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * add-pagos-cybersource: REST API authentication against vectors computed by hand (Python hashlib/hmac) following
 * «Getting Started with REST»: digest, HTTP signature and JWT with a shared secret.
 */
class CybersourceRestAuthTest {

    private static final byte[] BODY = "{\"clientReferenceInformation\":{\"code\":\"test123\"}}"
            .getBytes(StandardCharsets.UTF_8);
    private static final String PATH = "/pts/v2/payments/7417111702443232235535/voids";
    private static final Instant NOW = Instant.parse("2026-12-22T15:16:54Z");

    @Test
    void digestIsBase64OfSha256WithPrefix() {
        assertEquals("SHA-256=ak/ba9eib1v7IodSiorzrMWKjo6ZOLxR+gT7g9E+Qjs=",
                CybersourceRestAuth.httpSignatureDigest(BODY));
    }

    @Test
    void httpSignatureMatchesTheHandComputedVector() {
        Map<String, String> headers = CybersourceRestAuth.httpSignature("POST", "apitest.cybersource.com", PATH, BODY,
                "motoria_test", "key-123", REST_SECRET, NOW);
        assertEquals("motoria_test", headers.get("v-c-merchant-id"));
        assertEquals("Tue, 22 Dec 2026 15:16:54 GMT", headers.get("v-c-date"));
        assertEquals("SHA-256=ak/ba9eib1v7IodSiorzrMWKjo6ZOLxR+gT7g9E+Qjs=", headers.get("digest"));
        assertEquals("keyid=\"key-123\", algorithm=\"HmacSHA256\", headers=\"host date request-target digest "
                + "v-c-merchant-id\", signature=\"/9stWS25TSc89vghhC1qPPQ1Zz9ulSIX2SSPmw5wIeI=\"", headers.get("signature"));
    }

    @Test
    void httpSignatureWithoutBodyHasNoDigest() {
        Map<String, String> headers = CybersourceRestAuth.httpSignature("GET", "apitest.cybersource.com",
                "/tss/v2/transactions/1", null, "motoria_test", "key-123", REST_SECRET, NOW);
        assertFalse(headers.containsKey("digest"));
        assertEquals("host: h\ndate: d\nrequest-target: get /x\nv-c-merchant-id: m",
                CybersourceRestAuth.httpSignatureString("h", "d", "GET", "/x", null, "m"));
    }

    @Test
    void jwtMatchesTheHandComputedVector() {
        String token = CybersourceRestAuth.jwt("POST", "apitest.cybersource.com", PATH, BODY, "motoria_test",
                "key-123", REST_SECRET, NOW, UUID.fromString("6643fb9a-8093-47c6-95d3-8d69785b5e62"));
        assertEquals("eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCIsImtpZCI6ImtleS0xMjMifQ."
                + "eyJkaWdlc3QiOiJhay9iYTllaWIxdjdJb2RTaW9yenJNV0tqbzZaT0x4UitnVDdnOUUrUWpzPSIsImRpZ2VzdEFsZ29yaXRobSI6"
                + "IlNIQS0yNTYiLCJpYXQiOjE3OTc5NTI2MTQsImV4cCI6MTc5Nzk1MjY3NCwicmVxdWVzdC1tZXRob2QiOiJwb3N0IiwicmVxdWVz"
                + "dC1yZXNvdXJjZS1wYXRoIjoiL3B0cy92Mi9wYXltZW50cy83NDE3MTExNzAyNDQzMjMyMjM1NTM1L3ZvaWRzIiwicmVxdWVzdC1o"
                + "b3N0IjoiYXBpdGVzdC5jeWJlcnNvdXJjZS5jb20iLCJpc3MiOiJtb3RvcmlhX3Rlc3QiLCJqdGkiOiI2NjQzZmI5YS04MDkzLTQ3"
                + "YzYtOTVkMy04ZDY5Nzg1YjVlNjIiLCJ2LWMtand0LXZlcnNpb24iOiIyIiwidi1jLW1lcmNoYW50LWlkIjoibW90b3JpYV90ZXN0"
                + "In0.RuNqUugag9vxT2pAPkMonKakAUOsmYwh0nJxzyaQMDw", token);
    }

    @Test
    void jwtExpiresWithinTwoMinutesAndOmitsDigestWithoutBody() {
        String claims = CybersourceRestAuth.jwtClaims("GET", "apitest.cybersource.com", "/tss/v2/transactions/1", null,
                "m", NOW, UUID.randomUUID());
        assertFalse(claims.contains("digest"));
        assertEquals(true, claims.contains("\"iat\":1797952614,\"exp\":1797952674"));
    }
}
