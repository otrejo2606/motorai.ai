package ai.motoria.assistedsale.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-plan-maestro-comercial D6: transitions of a request and the attribution window of a buyer. */
class AssistedSaleTest {

    private final Instant now = Instant.parse("2026-12-21T15:00:00Z");

    private AssistedSale sale() {
        return AssistedSale.request(UUID.randomUUID(), "MOT-2587", "Toyota RAV4 2019", UUID.randomUUID(), false,
                "BCD123", AssistedSaleCommissionTest.PRIVATE, now);
    }

    private AssistedSale.Closing closing(boolean attributed) {
        AssistedSaleCommission.Result result = AssistedSaleCommission.compute(new BigDecimal("20000"),
                AssistedSaleCommissionTest.PRIVATE, attributed, false);
        return new AssistedSale.Closing(new BigDecimal("20000"), "USD", null, new BigDecimal("20000"),
                "Escritura 123 del notario aliado", null, attributed, false, result, "admin", now);
    }

    @Test
    void theTermsAreCopiedWithTheirVersion() {
        AssistedSale sale = sale();
        assertEquals(AssistedSaleStatus.REQUESTED, sale.getStatus());
        assertEquals("2026-12-21", sale.getTermsVersion());
        assertEquals(now, sale.getTermsAcceptedAt());
        assertEquals("PRIVATE", sale.getSellerKind());
        assertEquals(AssistedSaleCommissionTest.PRIVATE, sale.terms());
    }

    @Test
    void neverClosedBeforeMotoriaAcceptedTheService() {
        AssistedSale sale = sale();
        assertThrows(IllegalStateException.class, () -> sale.close(closing(true)));
        sale.accept("analyst", now);
        sale.close(closing(true));
        assertEquals(AssistedSaleStatus.CLOSED, sale.getStatus());
        assertEquals(new BigDecimal("200.00"), sale.getCommission());
        assertTrue(sale.chargeable());
        assertThrows(IllegalStateException.class, () -> sale.cancel("Ya no", "admin", now), "closed: no cancel");
    }

    @Test
    void aSaleOutsideTheServiceHasNothingToCharge() {
        AssistedSale sale = sale();
        sale.accept("analyst", now);
        sale.close(closing(false));
        assertEquals(new BigDecimal("0.00"), sale.getCommission());
        assertFalse(sale.chargeable());
        assertEquals(CommissionChargeStatus.NONE, sale.getChargeStatus());
    }

    @Test
    void theChargeIsPaidOnlyOnceAndCanBeIssuedAgainWhenUnpaid() {
        AssistedSale sale = sale();
        sale.accept("analyst", now);
        sale.close(closing(true));
        UUID first = UUID.randomUUID();
        sale.chargeOpened(first);
        assertFalse(sale.chargeable());
        sale.chargeUnpaid(first);
        assertTrue(sale.chargeable());
        UUID second = UUID.randomUUID();
        sale.chargeOpened(second);
        assertFalse(sale.chargePaid(first, now), "an old charge does not count");
        assertTrue(sale.chargePaid(second, now));
        assertEquals(CommissionChargeStatus.PAID, sale.getChargeStatus());
        assertFalse(sale.chargePaid(second, now));
    }

    @Test
    void cancellingNeedsAReason() {
        AssistedSale sale = sale();
        assertThrows(IllegalArgumentException.class, () -> sale.cancel(" ", "seller", now));
        sale.cancel("Lo vendí a un familiar", "seller", now);
        assertEquals(AssistedSaleStatus.CANCELLED, sale.getStatus());
        assertThrows(IllegalStateException.class, () -> sale.accept("analyst", now));
    }

    @Test
    void aBuyerIsAttributableWithinTheWindowAndNeverAsAPreviousContact() {
        UUID request = UUID.randomUUID();
        LocalDate introduced = LocalDate.of(2026, 12, 1);
        AssistedSaleLead lead = AssistedSaleLead.of(request, "Ana", "8888-7777", introduced, false, null);
        assertTrue(lead.attributableOn(introduced, 30));
        assertTrue(lead.attributableOn(introduced.plusDays(30), 30), "last day of the window");
        assertFalse(lead.attributableOn(introduced.plusDays(31), 30), "after the window");
        assertFalse(lead.attributableOn(introduced.minusDays(1), 30), "before the introduction");
        AssistedSaleLead previous = AssistedSaleLead.of(request, "Luis", "8888-6666", introduced, true, "Ya lo conocía");
        assertFalse(previous.attributableOn(introduced.plusDays(3), 30));
    }
}
