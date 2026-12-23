package ai.motoria.parts.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-marketplace-accesorios: half-month periods and the net paid to a store. */
class StoreSettlementTest {

    @Test
    void halfMonthPeriods() {
        SettlementPeriod first = SettlementPeriod.parse("2026-11-1");
        assertEquals(LocalDate.of(2026, 11, 1), first.firstDay());
        assertEquals(LocalDate.of(2026, 11, 15), first.lastDay());
        SettlementPeriod second = SettlementPeriod.parse("2026-11-2");
        assertEquals(LocalDate.of(2026, 11, 30), second.lastDay());
        assertEquals(Instant.parse("2026-12-01T06:00:00Z"), second.end(ZoneId.of("America/Costa_Rica")));
        assertEquals("2026-12-1", SettlementPeriod.lastClosed(LocalDate.of(2026, 12, 22), true).toString());
        assertEquals("2026-11-2", SettlementPeriod.lastClosed(LocalDate.of(2026, 12, 3), true).toString());
        assertEquals("2026-11", SettlementPeriod.lastClosed(LocalDate.of(2026, 12, 3), false).toString());
        assertEquals(new SettlementPeriod(YearMonth.of(2026, 12), 1), SettlementPeriod.parse("2026-12-1"));
        assertTrue(first.closedOn(LocalDate.of(2026, 11, 16)));
        assertFalse(second.closedOn(LocalDate.of(2026, 11, 30)));
        assertThrows(IllegalArgumentException.class, () -> SettlementPeriod.parse("2026-11-3"));
    }

    @Test
    void netIsSalesMinusCommissionMinusRefunds() {
        Instant now = Instant.parse("2026-12-10T15:00:00Z");
        PartsOrder sold = completed(now);
        PartsOrder refunded = completed(now);
        StoreLedgerEntry commission = StoreLedgerEntry.commission(refunded, refunded.getProductsTotal(),
                new BigDecimal("10"), new BigDecimal("4500"), now);
        List<StoreLedgerEntry> lines = List.of(StoreLedgerEntry.sale(sold, now),
                StoreLedgerEntry.commission(sold, sold.getProductsTotal(), new BigDecimal("10"),
                        new BigDecimal("4500"), now),
                StoreLedgerEntry.sale(refunded, now), commission, StoreLedgerEntry.refund(refunded, now),
                StoreLedgerEntry.commissionReversal(commission, now));
        StoreSettlement settlement = StoreSettlement.issue(sold.getStoreId(), SettlementPeriod.parse("2026-12-1"),
                lines, now);
        assertEquals(new BigDecimal("97000.00"), settlement.getSalesTotal());
        assertEquals(new BigDecimal("4500.00"), settlement.getCommissionTotal());
        assertEquals(new BigDecimal("48500.00"), settlement.getRefundsTotal());
        assertEquals(new BigDecimal("44000.00"), settlement.getNetAmount());
        assertTrue(lines.stream().allMatch(line -> settlement.getId().equals(line.getSettlementId())));
        assertThrows(IllegalArgumentException.class, () -> settlement.markPaid(" ", LocalDate.now(), "bo", null, now));
        settlement.markPaid("TRF-001", LocalDate.of(2026, 12, 17), "bo@motoriacr.com", null, now);
        assertEquals(StoreSettlement.PAID, settlement.getStatus());
        assertThrows(IllegalStateException.class,
                () -> settlement.markPaid("TRF-002", LocalDate.of(2026, 12, 17), "bo", null, now));
        assertEquals(new BigDecimal("4500.00"), StoreLedgerEntry.feeOf(new BigDecimal("45000"), new BigDecimal("10")));
    }

    @Test
    void aNegativeNetIsOwedByTheStoreAndIsNeverMarkedPaid() {
        Instant now = Instant.parse("2026-12-10T15:00:00Z");
        PartsOrder sold = completed(now);
        PartsOrder refunded = completed(now);
        StoreLedgerEntry commission = StoreLedgerEntry.commission(refunded, refunded.getProductsTotal(),
                new BigDecimal("10"), new BigDecimal("4500"), now);
        // A refund of a sale of an earlier period: the period gives back more than it sold.
        List<StoreLedgerEntry> lines = List.of(StoreLedgerEntry.sale(sold, now), commission,
                StoreLedgerEntry.refund(refunded, now), StoreLedgerEntry.refund(sold, now));
        StoreSettlement settlement = StoreSettlement.issue(sold.getStoreId(), SettlementPeriod.parse("2026-12-1"),
                lines, now);

        assertTrue(settlement.getNetAmount().signum() < 0, settlement.getNetAmount().toString());
        assertEquals(StoreSettlement.RECEIVABLE, settlement.getStatus());
        assertTrue(settlement.isReceivable());
        assertThrows(IllegalStateException.class,
                () -> settlement.markPaid("TRF-001", LocalDate.of(2026, 12, 17), "bo", null, now));
        settlement.markCollected("SINPE-77", LocalDate.of(2026, 12, 18), "bo", null, now);
        assertEquals(StoreSettlement.COLLECTED, settlement.getStatus());
        assertThrows(IllegalStateException.class,
                () -> settlement.markCollected("SINPE-78", LocalDate.of(2026, 12, 18), "bo", null, now));
    }

    private static PartsOrder completed(Instant now) {
        PartsOrder order = PartsOrderTest.online(DeliveryOption.SHIPPING, PartsOrderTest.mats());
        order.attachCharge(java.util.UUID.randomUUID());
        order.markPaid(now, Duration.ofHours(24));
        return order;
    }
}
