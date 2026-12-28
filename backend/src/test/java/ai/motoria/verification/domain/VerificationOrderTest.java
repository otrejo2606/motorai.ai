package ai.motoria.verification.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * add-orden-verificacion D2: state machine of an order, payment gating and the share token.
 */
class VerificationOrderTest {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");
    private final UUID chargeId = UUID.randomUUID();

    static VerificationOrder order(VerificationLevel level) {
        return VerificationOrder.create("VER-ABC23", UUID.randomUUID(), "CR", "BCD123", null, level,
                new BigDecimal(level == VerificationLevel.FULL ? "99" : "29"), "USD", "Ana Mora", "+506 8888 0000",
                null, level == VerificationLevel.FULL, "2026-12");
    }

    private VerificationOrder paid(VerificationLevel level) {
        VerificationOrder order = order(level);
        order.attachCharge(chargeId);
        assertTrue(order.markPaid(chargeId, NOW));
        return order;
    }

    @Test
    void fullNeedsTheOwnerConsent() {
        assertThrows(IllegalStateException.class, () -> VerificationOrder.create("VER-ABC23", UUID.randomUUID(), "CR",
                "BCD123", null, VerificationLevel.FULL, new BigDecimal("99"), "USD", "Ana", "88880000", null, false,
                "2026-12"));
    }

    @Test
    void theServiceStartsOnlyAfterThePayment() {
        VerificationOrder order = order(VerificationLevel.BASIC);
        order.attachCharge(chargeId);

        assertEquals(VerificationStatus.PENDING_PAYMENT, order.getStatus());
        assertThrows(IllegalStateException.class, () -> order.start("analyst", NOW));
        assertFalse(order.markPaid(UUID.randomUUID(), NOW), "another charge never pays this order");
        assertTrue(order.markPaid(chargeId, NOW));
        assertEquals(VerificationStatus.PAID, order.getStatus());
        assertFalse(order.markPaid(chargeId, NOW), "a second payment is not accepted");
    }

    @Test
    void anUnpaidChargeCancelsTheOrderAndALatePaymentIsRefused() {
        VerificationOrder order = order(VerificationLevel.BASIC);
        order.attachCharge(chargeId);
        order.cancelUnpaid(chargeId, NOW);

        assertEquals(VerificationStatus.CANCELLED, order.getStatus());
        assertFalse(order.markPaid(chargeId, NOW));
    }

    @Test
    void theRequesterCanCancelOnlyBeforePaying() {
        VerificationOrder order = order(VerificationLevel.BASIC);
        order.attachCharge(chargeId);
        order.cancelByRequester(NOW);
        assertEquals(VerificationStatus.CANCELLED, order.getStatus());

        VerificationOrder paid = paid(VerificationLevel.BASIC);
        assertThrows(IllegalStateException.class, () -> paid.cancelByRequester(NOW));
    }

    @Test
    void aBasicOrderIsDeliveredWithRegistryAiReviewAndConclusion() {
        VerificationOrder order = paid(VerificationLevel.BASIC);
        order.start("analyst", NOW);
        assertEquals("REGISTRY", order.missingForDelivery());
        assertThrows(IllegalStateException.class, order::waitForOwner);

        order.recordRegistry(UUID.randomUUID(), VerificationOrder.REGISTRY_WAITING, NOW);
        assertEquals("REGISTRY", order.missingForDelivery(), "registry data waiting for the analyst");
        order.recordRegistry(UUID.randomUUID(), "DATA", NOW);
        assertEquals("AI_SUMMARY", order.missingForDelivery());
        order.saveResults("Sin daños visibles en las fotos", "ignored for BASIC", "Vehículo sin hallazgos",
                VerificationVerdict.NO_FINDINGS);
        assertNull(order.getMechanicalSummary());
        assertNull(order.missingForDelivery());

        order.deliver(NOW);
        assertEquals(VerificationStatus.DELIVERED, order.getStatus());
        assertTrue(order.getStatus().isClosed());
    }

    @Test
    void aFullOrderNeedsThePartnerAndTheMechanicalReview() {
        VerificationOrder order = paid(VerificationLevel.FULL);
        order.start("analyst", NOW);
        assertThrows(IllegalStateException.class, order::waitForOwner, "a partner first");
        order.assignPartner(UUID.randomUUID());
        order.waitForOwner();
        assertEquals(VerificationStatus.WAITING_OWNER, order.getStatus());
        order.recordRegistry(UUID.randomUUID(), "DATA", NOW);
        order.saveResults("Fotos sin hallazgos", null, "Listo", VerificationVerdict.OBSERVATIONS);
        assertEquals("STATUS", order.missingForDelivery());
        order.ownerReady();
        assertEquals("MECHANICAL_REVIEW", order.missingForDelivery());
        order.saveResults("Fotos sin hallazgos", "Frenos al 40 %", "Con observaciones", VerificationVerdict.OBSERVATIONS);

        order.deliver(NOW);
        assertEquals(VerificationStatus.DELIVERED, order.getStatus());
    }

    @Test
    void aPaidOrderThatCannotBeDeliveredIsRefunded() {
        VerificationOrder order = paid(VerificationLevel.FULL);
        order.start("analyst", NOW);
        order.refund("El propietario no autorizó la revisión", NOW);

        assertEquals(VerificationStatus.REFUNDED, order.getStatus());
        assertThrows(IllegalStateException.class, () -> order.refund("again", NOW));
        VerificationOrder unpaid = order(VerificationLevel.BASIC);
        assertThrows(IllegalStateException.class, () -> unpaid.refund("never paid", NOW));
    }

    @Test
    void theShareTokenIsStoredHashedExpiresAndIsReplaced() {
        VerificationOrder order = paid(VerificationLevel.BASIC);
        assertThrows(IllegalStateException.class, () -> order.issueShareToken(NOW, Duration.ofDays(30)),
                "only a delivered report is shared");
        order.start("analyst", NOW);
        order.recordRegistry(UUID.randomUUID(), "NO_DATA", NOW);
        order.saveResults("Fotos", null, "Conclusión", VerificationVerdict.NO_FINDINGS);
        order.deliver(NOW);

        String first = order.issueShareToken(NOW, Duration.ofDays(30));
        assertTrue(ReportTokens.wellFormed(first));
        assertEquals(ReportTokens.hash(first), order.getReportTokenHash());
        assertNotEquals(first, order.getReportTokenHash());
        assertTrue(order.sharedReportReadable(NOW.plus(Duration.ofDays(29))));
        assertFalse(order.sharedReportReadable(NOW.plus(Duration.ofDays(30))));

        String second = order.issueShareToken(NOW, Duration.ofDays(30));
        assertNotEquals(first, second);
        assertEquals(ReportTokens.hash(second), order.getReportTokenHash());

        order.revokeShareToken();
        assertFalse(order.sharedReportReadable(NOW));
    }

    @Test
    void platesAndCodes() {
        assertEquals("BCD123", VerificationPlate.normalize(" bcd 123 "));
        assertEquals("CL-24567", VerificationPlate.normalize("cl-24567"));
        assertEquals(12, VerificationPlate.normalize("ABCDEFGHIJ123456").length());
        assertFalse(VerificationPlate.isValid("AB"));
        assertFalse(VerificationPlate.isValid("ABCDEF"));
        assertTrue(VerificationPlate.isValid("123456"));
        for (int index = 0; index < 50; index++) {
            assertTrue(VerificationCodes.FORMAT.matcher(VerificationCodes.next()).matches());
        }
        assertFalse(ReportTokens.wellFormed("../../etc"));
        assertFalse(ReportTokens.wellFormed(null));
    }
}
