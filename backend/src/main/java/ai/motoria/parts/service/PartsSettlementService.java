package ai.motoria.parts.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.parts.domain.LedgerKind;
import ai.motoria.parts.domain.PartsOrder;
import ai.motoria.parts.domain.PartsStore;
import ai.motoria.parts.domain.SettlementPeriod;
import ai.motoria.parts.domain.StoreLedgerEntry;
import ai.motoria.parts.domain.StoreSettlement;
import ai.motoria.parts.dto.PartsRequests;
import ai.motoria.parts.dto.PartsViews;
import ai.motoria.parts.exception.PartsErrorCodes;
import ai.motoria.parts.repository.PartsOrderRepository;
import ai.motoria.parts.repository.PartsStoreRepository;
import ai.motoria.parts.repository.StoreLedgerRepository;
import ai.motoria.parts.repository.StoreSettlementRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Payment to each store (add-marketplace-accesorios), following the settlement pattern of the banks: at the close of
 * a period (half month by default, or month) the movements accrued and not yet settled up to its end — sales collected
 * online, Motoria's commission and refunds — one settlement per store and period. Sales only enter when the order
 * completes, after the return window. A store already settled for that period is left as it is: what it accrued after
 * the close goes to the next period. The backoffice closes a settlement registering the bank transfer.
 */
@ApplicationScoped
public class PartsSettlementService {

    @Inject
    StoreSettlementRepository settlements;

    @Inject
    StoreLedgerRepository ledger;

    @Inject
    PartsOrderRepository orders;

    @Inject
    PartsStoreRepository stores;

    @Inject
    StoreService storeService;

    @Inject
    CurrentUser currentUser;

    @Inject
    PartsSettings settings;

    @Transactional
    public List<PartsViews.Settlement> generate(String text, Instant now) {
        SettlementPeriod period = period(text);
        boolean semimonthly = settings.settlementFrequency() == PartsSettings.SettlementFrequency.SEMIMONTHLY;
        if (period.semimonthly() != semimonthly) {
            throw new BusinessRuleException(PartsErrorCodes.PARTS_SETTLEMENT_PERIOD_INVALID,
                    semimonthly ? "The period must be a half month (YYYY-MM-1 or YYYY-MM-2)" : "The period must be YYYY-MM");
        }
        LocalDate today = LocalDate.ofInstant(now, settings.zone());
        if (!period.closedOn(today)) {
            throw new BusinessRuleException(PartsErrorCodes.PARTS_SETTLEMENT_PERIOD_INVALID,
                    "Only a closed period can be settled");
        }
        Instant end = period.end(settings.zone());
        List<PartsViews.Settlement> result = new ArrayList<>();
        for (UUID storeId : ledger.storesWithUnsettled(end)) {
            if (settlements.find(storeId, period.toString()).isPresent()) {
                continue;
            }
            List<StoreLedgerEntry> lines = ledger.unsettledBefore(storeId, end);
            if (lines.isEmpty()) {
                continue;
            }
            StoreSettlement settlement = StoreSettlement.issue(storeId, period, lines, now);
            settlements.persist(settlement);
            Log.infov("parts.settlement.issued store={0} period={1} lines={2} net={3}", storeId, period,
                    lines.size(), settlement.getNetAmount());
            result.add(PartsViewMapper.settlement(settlement, stores.findById(storeId), lines(lines)));
        }
        return result;
    }

    @Transactional
    @Audited
    public List<PartsViews.Settlement> generateNow(String period) {
        return generate(period, Instant.now());
    }

    /** The last closed period with the configured frequency (the job settles it). */
    public String lastClosedPeriod() {
        return SettlementPeriod.lastClosed(settings.today(),
                settings.settlementFrequency() == PartsSettings.SettlementFrequency.SEMIMONTHLY).toString();
    }

    @Transactional
    public List<PartsViews.Settlement> list(String period, UUID storeId) {
        if (period != null) {
            period(period);
        }
        Map<UUID, PartsStore> byId = stores.listAll().stream()
                .collect(Collectors.toMap(PartsStore::getId, Function.identity()));
        return settlements.search(storeId, period).stream()
                .map(settlement -> PartsViewMapper.settlement(settlement, byId.get(settlement.getStoreId()), List.of()))
                .toList();
    }

    @Transactional
    public PartsViews.Settlement detail(UUID id) {
        StoreSettlement settlement = find(id);
        return PartsViewMapper.settlement(settlement, stores.findById(settlement.getStoreId()),
                lines(ledger.ofSettlement(id)));
    }

    @Transactional
    public String csv(UUID id) {
        return PartsSettlementCsv.write(detail(id));
    }

    @Transactional
    @Audited
    public PartsViews.Settlement markPaid(UUID id, PartsRequests.MarkPaid request) {
        StoreSettlement settlement = find(id);
        String by = currentUser.email().orElse(String.valueOf(currentUser.id()));
        try {
            if (settlement.isReceivable()) {
                // Negative net: the transfer registered is the store paying Motoria; it is never «paid» to the store.
                settlement.markCollected(request.transferReference(), request.transferDate(), by, request.note(),
                        Instant.now());
            } else {
                settlement.markPaid(request.transferReference(), request.transferDate(), by, request.note(),
                        Instant.now());
            }
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(PartsErrorCodes.PARTS_SETTLEMENT_PAID, exception.getMessage());
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(PartsErrorCodes.PARTS_SETTLEMENT_PERIOD_INVALID, exception.getMessage(),
                    List.of(exception.getMessage()));
        }
        return detail(id);
    }

    /** Accrued and not settled yet of a store (backoffice or the store itself). */
    @Transactional
    public PartsViews.Pending pending(UUID storeId) {
        List<StoreLedgerEntry> rows = ledger.unsettled(storeId);
        BigDecimal net = rows.stream().map(StoreLedgerEntry::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal commission = rows.stream().filter(row -> row.getKind() == LedgerKind.COMMISSION
                || row.getKind() == LedgerKind.COMMISSION_REVERSAL).map(StoreLedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).negate();
        return new PartsViews.Pending(net, commission, lines(rows));
    }

    // ---------- store portal ----------

    @Transactional
    public List<PartsViews.Settlement> mine() {
        return list(null, storeService.myStoreId());
    }

    @Transactional
    public PartsViews.Settlement myDetail(UUID id) {
        if (!find(id).getStoreId().equals(storeService.myStoreId())) {
            throw new NotFoundException(PartsErrorCodes.PARTS_SETTLEMENT_NOT_FOUND, "Settlement not found");
        }
        return detail(id);
    }

    @Transactional
    public String myCsv(UUID id) {
        return PartsSettlementCsv.write(myDetail(id));
    }

    @Transactional
    public PartsViews.Pending myPending() {
        return pending(storeService.myStoreId());
    }

    // ---------- internals ----------

    private StoreSettlement find(UUID id) {
        return settlements.findByIdOptional(id).orElseThrow(() -> new NotFoundException(
                PartsErrorCodes.PARTS_SETTLEMENT_NOT_FOUND, "Settlement not found"));
    }

    private List<PartsViews.LedgerLine> lines(List<StoreLedgerEntry> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> codes = orders.byIds(rows.stream().map(StoreLedgerEntry::getOrderId).distinct().toList())
                .stream().collect(Collectors.toMap(PartsOrder::getId, PartsOrder::getCode));
        return rows.stream().map(row -> PartsViewMapper.line(row, codes.get(row.getOrderId()))).toList();
    }

    static SettlementPeriod period(String text) {
        try {
            return SettlementPeriod.parse(text);
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException(PartsErrorCodes.PARTS_SETTLEMENT_PERIOD_INVALID,
                    "The period must be YYYY-MM-1, YYYY-MM-2 or YYYY-MM");
        }
    }
}
