package ai.motoria.coverage.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-respaldo-aliados D11: the included warranty activates only with a sale while the certification is current. */
class IncludedWarrantyTest {

    private static final Instant NOW = Instant.parse("2026-12-20T15:00:00Z");

    static IncludedWarranty onSale(Instant validUntil) {
        IncludedWarranty warranty = IncludedWarranty.enroll(UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("74"),
                "USD", 3, "2026-12");
        UUID charge = UUID.randomUUID();
        warranty.attachCharge(charge);
        assertFalse(warranty.markPaid(UUID.randomUUID(), NOW), "another charge does not pay it");
        assertTrue(warranty.markPaid(charge, NOW));
        assertEquals(IncludedWarrantyStatus.AWAITING_CERTIFICATION, warranty.getStatus());
        assertFalse(warranty.sellsWithWarranty(NOW), "no badge before the certificate");
        warranty.certified(UUID.randomUUID(), validUntil);
        return warranty;
    }

    static Contract contract(IncludedWarranty warranty, UUID buyer, Instant start) {
        return Contract.issue(CoverageProduct.WARRANTY, null, warranty.getId(), buyer, null, "COL-1", start,
                start.plus(Duration.ofDays(90)), "WhatsApp", new Contract.Terms(3,
                        EnumSet.copyOf(ClaimComponent.POWERTRAIN), null, null, "USD", 30, 1000, null, null));
    }

    @Test
    void theSaleActivatesTheCoverageForTheBuyer() {
        IncludedWarranty warranty = onSale(NOW.plus(Duration.ofDays(60)));
        assertTrue(warranty.sellsWithWarranty(NOW));
        UUID buyer = UUID.randomUUID();
        Contract contract = contract(warranty, buyer, NOW);
        assertThrows(IllegalStateException.class, () -> warranty.activate(UUID.randomUUID(), NOW, contract),
                "the contract names the buyer");
        warranty.activate(buyer, NOW, contract);
        assertEquals(IncludedWarrantyStatus.ACTIVE, warranty.getStatus());
        assertEquals(buyer, warranty.getBuyerId());
        assertFalse(warranty.sellsWithWarranty(NOW), "sold: the listing no longer advertises it");
        assertTrue(contract.coversAt(NOW.plusSeconds(60)));
    }

    @Test
    void anExpiredCertificationWithoutSaleActivatesNothing() {
        Instant validUntil = NOW.plus(Duration.ofDays(1));
        IncludedWarranty warranty = onSale(validUntil);
        Instant later = validUntil.plus(Duration.ofDays(1));
        assertFalse(warranty.sellsWithWarranty(later), "the badge disappears with the certification");
        UUID buyer = UUID.randomUUID();
        assertThrows(IllegalStateException.class, () -> warranty.activate(buyer, later, contract(warranty, buyer, later)),
                "a sale after the certification ended does not activate it");
        assertTrue(warranty.expireIfUnsold(later));
        assertEquals(IncludedWarrantyStatus.EXPIRED_UNSOLD, warranty.getStatus());
        assertFalse(warranty.expireIfUnsold(later));
        assertThrows(IllegalStateException.class, () -> warranty.activate(buyer, NOW, contract(warranty, buyer, NOW)));
    }

    @Test
    void aSaleInsideTheValidityStillCountsWhenRegisteredLater() {
        Instant validUntil = NOW.plus(Duration.ofDays(1));
        IncludedWarranty warranty = onSale(validUntil);
        UUID buyer = UUID.randomUUID();
        warranty.activate(buyer, NOW, contract(warranty, buyer, NOW));
        assertEquals(NOW, warranty.getSoldAt());
    }

    @Test
    void anUnpaidSurchargeCancelsTheEnrollment() {
        IncludedWarranty warranty = IncludedWarranty.enroll(UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("74"),
                "USD", 3, "2026-12");
        UUID charge = UUID.randomUUID();
        warranty.attachCharge(charge);
        warranty.cancelUnpaid(charge, NOW);
        assertEquals(IncludedWarrantyStatus.CANCELLED, warranty.getStatus());
        assertThrows(IllegalStateException.class, () -> warranty.certified(UUID.randomUUID(), NOW.plusSeconds(10)));
        assertThrows(IllegalArgumentException.class, () -> IncludedWarranty.enroll(UUID.randomUUID(), UUID.randomUUID(),
                BigDecimal.ZERO, "USD", 3, "v"));
    }
}
