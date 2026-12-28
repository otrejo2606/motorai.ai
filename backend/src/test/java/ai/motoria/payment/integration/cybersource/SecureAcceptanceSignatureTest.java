package ai.motoria.payment.integration.cybersource;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static ai.motoria.payment.integration.cybersource.CybersourceFixtures.SECRET;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * add-pagos-cybersource: the Secure Acceptance signature against vectors computed by hand (Python hmac, outside this
 * code) following the guide: HMAC-SHA256 of "name=value" joined by commas, in signed_field_names order, Base64.
 */
class SecureAcceptanceSignatureTest {

    static Map<String, String> request() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("access_key", CybersourceFixtures.ACCESS_KEY);
        fields.put("profile_id", CybersourceFixtures.PROFILE_ID);
        fields.put("transaction_uuid", "02815b4f08e56882751a043839b7b481");
        fields.put("signed_date_time", "2026-12-22T15:16:54Z");
        fields.put("locale", "es-mx");
        fields.put("transaction_type", "sale");
        fields.put("reference_number", CybersourceFixtures.CHARGE);
        fields.put("amount", "15000.00");
        fields.put("currency", "CRC");
        fields.put("signed_field_names", String.join(",", fields.keySet()) + ",signed_field_names");
        return fields;
    }

    @Test
    void dataToSignFollowsSignedFieldNames() {
        Map<String, String> fields = request();
        assertEquals("access_key=a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6,profile_id=0FFEAFFB-8171-4F34-A22D-1CD38A28A384,"
                        + "transaction_uuid=02815b4f08e56882751a043839b7b481,signed_date_time=2026-12-22T15:16:54Z,"
                        + "locale=es-mx,transaction_type=sale,reference_number=5b0e6a3c-2a4d-4f7e-9b1a-0c3d5e7f9a11,"
                        + "amount=15000.00,currency=CRC,signed_field_names=access_key,profile_id,transaction_uuid,"
                        + "signed_date_time,locale,transaction_type,reference_number,amount,currency,"
                        + "signed_field_names",
                SecureAcceptanceSignature.dataToSign(fields, fields.get("signed_field_names")));
    }

    @Test
    void requestSignatureMatchesTheHandComputedVector() {
        Map<String, String> fields = request();
        assertEquals("fNM/MsRJaeVQAxRTXFof/KDAdXBVYVGeSPAJGG2EQVY=",
                SecureAcceptanceSignature.sign(fields, fields.get("signed_field_names"), SECRET));
    }

    @Test
    void responseSignedByCybersourceVerifies() {
        SecureAcceptanceResponse response = SecureAcceptanceResponse.parse(acceptBody().getBytes(StandardCharsets.UTF_8));
        assertTrue(response.verify(CybersourceFixtures.settings("https://apitest.cybersource.com", "jwt")));
        // The masked card number was not signed: it is never read.
        assertTrue(response.signed("req_card_number").isEmpty());
        assertEquals(CybersourceFixtures.CHARGE, response.chargeId().orElseThrow().toString());
        assertEquals(CybersourceDecision.ACCEPT, response.decision().orElseThrow());
    }

    @Test
    void wrongSecretAlteredFieldOrMissingSignatureDoNotVerify() {
        CybersourceSettings settings = CybersourceFixtures.settings("https://apitest.cybersource.com", "jwt");
        String body = acceptBody();
        assertFalse(SecureAcceptanceSignature.verify(SecureAcceptanceResponseTestAccess.fields(body), "another-secret"));
        assertFalse(SecureAcceptanceResponse.parse(body.replace("req_amount=15000.00", "req_amount=1.00")
                .getBytes(StandardCharsets.UTF_8)).verify(settings));
        assertFalse(SecureAcceptanceResponse.parse(body.replace("decision=ACCEPT", "decision=DECLINE")
                .getBytes(StandardCharsets.UTF_8)).verify(settings));
        assertFalse(SecureAcceptanceResponse.parse(body.replaceAll("&signature=[^&]*", "")
                .getBytes(StandardCharsets.UTF_8)).verify(settings));
        // An unknown profile is never verified with another profile's key.
        assertFalse(SecureAcceptanceResponse.parse(body.replace(CybersourceFixtures.PROFILE_ID,
                "99999999-8171-4F34-A22D-1CD38A28A384").getBytes(StandardCharsets.UTF_8)).verify(settings));
    }

    @Test
    void aRepeatedFieldMakesTheBodyUnreadable() {
        assertThrows(IllegalArgumentException.class, () -> SecureAcceptanceResponse.parse(
                (acceptBody() + "&decision=DECLINE").getBytes(StandardCharsets.UTF_8)));
    }

    /** ACCEPT response signed by hand (Python) with {@link CybersourceFixtures#SECRET}. */
    static String acceptBody() {
        return "decision=ACCEPT&reason_code=100&transaction_id=7417111702443232235535"
                + "&req_reference_number=5b0e6a3c-2a4d-4f7e-9b1a-0c3d5e7f9a11&req_amount=15000.00"
                + "&auth_amount=15000.00&req_currency=CRC&req_profile_id=0FFEAFFB-8171-4F34-A22D-1CD38A28A384"
                + "&req_access_key=a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6&req_transaction_uuid=02815b4f08e56882751a043839b7b481"
                + "&signed_date_time=2026-12-22T15%3A18%3A02Z&signed_field_names=decision%2Creason_code%2Ctransaction_id"
                + "%2Creq_reference_number%2Creq_amount%2Cauth_amount%2Creq_currency%2Creq_profile_id%2Creq_access_key"
                + "%2Creq_transaction_uuid%2Csigned_date_time%2Csigned_field_names"
                + "&signature=3odKq%2Bh8FRQMGx9dIUOzDgrL3xevAMZcXBy0YHGQXhg%3D&req_card_number=xxxxxxxxxxxx1111";
    }
}
