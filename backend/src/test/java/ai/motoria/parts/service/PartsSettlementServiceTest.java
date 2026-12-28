package ai.motoria.parts.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.parts.domain.DeliveryOption;
import ai.motoria.parts.domain.PartsOrder;
import ai.motoria.parts.domain.PartsOrderTest;
import ai.motoria.parts.domain.StoreLedgerEntry;
import ai.motoria.parts.domain.StoreSettlement;
import ai.motoria.parts.dto.PartsViews;
import ai.motoria.parts.repository.PartsOrderRepository;
import ai.motoria.parts.repository.PartsStoreRepository;
import ai.motoria.parts.repository.StoreLedgerRepository;
import ai.motoria.parts.repository.StoreSettlementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-marketplace-accesorios: the half-month payment to the stores (closed period, already settled period). */
class PartsSettlementServiceTest {

    private final PartsSettlementService service = new PartsSettlementService();
    private final UUID storeId = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-22T15:00:00Z");

    @BeforeEach
    void setUp() {
        service.settlements = mock(StoreSettlementRepository.class);
        service.ledger = mock(StoreLedgerRepository.class);
        service.orders = mock(PartsOrderRepository.class);
        service.stores = mock(PartsStoreRepository.class);
        service.settings = PartsSettings.of(new BigDecimal("10"), PartsSettings.CommissionBase.PRODUCTS,
                BigDecimal.valueOf(30_000));
        when(service.orders.byIds(anyList())).thenReturn(List.of());
    }

    private List<StoreLedgerEntry> sale(Instant at) {
        PartsOrder order = PartsOrderTest.online(DeliveryOption.SHIPPING, PartsOrderTest.mats());
        order.attachCharge(UUID.randomUUID());
        order.markPaid(at, Duration.ofHours(24));
        return List.of(StoreLedgerEntry.sale(order, at), StoreLedgerEntry.commission(order, order.getProductsTotal(),
                new BigDecimal("10"), new BigDecimal("4500"), at));
    }

    @Test
    void onlyAClosedHalfMonth() {
        assertThrows(BusinessRuleException.class, () -> service.generate("2026-12-2", NOW), "still open");
        assertThrows(BusinessRuleException.class, () -> service.generate("2026-11", NOW), "monthly is not configured");
        assertThrows(BusinessRuleException.class, () -> service.generate("diciembre", NOW));
    }

    @Test
    void paysWhatWasAccruedUntilTheEndOfThePeriod() {
        List<StoreLedgerEntry> lines = sale(Instant.parse("2026-12-10T12:00:00Z"));
        when(service.ledger.storesWithUnsettled(any())).thenReturn(List.of(storeId));
        when(service.settlements.find(storeId, "2026-12-1")).thenReturn(Optional.empty());
        when(service.ledger.unsettledBefore(eq(storeId), eq(Instant.parse("2026-12-16T06:00:00Z")))).thenReturn(lines);
        List<PartsViews.Settlement> result = service.generate("2026-12-1", NOW);
        assertEquals(1, result.size());
        assertEquals(new BigDecimal("48500.00"), result.get(0).salesTotal());
        assertEquals(new BigDecimal("4500.00"), result.get(0).commissionTotal());
        assertEquals(new BigDecimal("44000.00"), result.get(0).netAmount());
        verify(service.settlements).persist(any(StoreSettlement.class));
    }

    @Test
    void aSettledPeriodIsLeftAndTheLateOnesWaitForTheNext() {
        when(service.ledger.storesWithUnsettled(any())).thenReturn(List.of(storeId));
        when(service.settlements.find(storeId, "2026-12-1")).thenReturn(Optional.of(mock(StoreSettlement.class)));
        assertTrue(service.generate("2026-12-1", NOW).isEmpty());
        verify(service.settlements, never()).persist(any(StoreSettlement.class));
    }

    /** Audit B2: the store name of the settlement never starts a formula nor breaks the row. */
    @Test
    void settlementCellsAreNeutralized() {
        assertEquals("\"'\t=1+1\"", PartsSettlementCsv.cell("\t=1+1"));
        assertEquals("\"'-2+3\"", PartsSettlementCsv.cell("-2+3"));
        assertEquals("\"Tienda\rDemo\"", PartsSettlementCsv.cell("Tienda\rDemo"));
        assertEquals("TiendaDemo", PartsSettlementCsv.cell("Tienda\u0007Demo"));
    }
}
