package ai.motoria.financing.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.OmniaBrainEventsPort;
import ai.motoria.common.port.OmniaBrainEventsPort.SettlementLine;
import ai.motoria.common.port.OmniaBrainEventsPort.SettlementReport;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.financing.domain.Bank;
import ai.motoria.financing.domain.BankAgreement;
import ai.motoria.financing.domain.CreditApplication;
import ai.motoria.financing.domain.CreditCommission;
import ai.motoria.financing.domain.FinancingSettlement;
import ai.motoria.financing.dto.RemunerationViews.CommissionLine;
import ai.motoria.financing.dto.RemunerationViews.SettlementView;
import ai.motoria.financing.exception.FinancingErrorCodes;
import ai.motoria.financing.repository.BankRepository;
import ai.motoria.financing.repository.CreditApplicationRepository;
import ai.motoria.financing.repository.CreditCommissionRepository;
import ai.motoria.financing.repository.FinancingSettlementRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Monthly settlement of each bank (add-estudio-crediticio D13): what was accrued and not yet settled up to the end of
 * the month, with the detail per request (MOT code, date, mode, amount), sent to OmniaBrain through the outbox as
 * {@code settlement.ready}. OmniaBrain invoices and collects; the backoffice marks it reconciled once the bank agrees.
 */
@ApplicationScoped
public class SettlementService {

    @Inject
    FinancingSettlementRepository settlements;

    @Inject
    CreditCommissionRepository commissions;

    @Inject
    CreditApplicationRepository applications;

    @Inject
    BankRepository banks;

    @Inject
    BankCatalogService catalogService;

    @Inject
    OmniaBrainEventsPort omniaBrain;

    @Inject
    CurrentUser currentUser;

    /** Job and backoffice: settles a closed month. A bank already settled for it is left as it is. */
    @Transactional
    public List<SettlementView> generate(String period, Instant now) {
        YearMonth month = month(period);
        if (!month.isBefore(YearMonth.from(now.atZone(BankAgreement.ZONE)))) {
            throw new BusinessRuleException(FinancingErrorCodes.SETTLEMENT_PERIOD_INVALID,
                    "Only a closed month can be settled");
        }
        Instant end = month.plusMonths(1).atDay(1).atStartOfDay(BankAgreement.ZONE).toInstant();
        List<SettlementView> result = new ArrayList<>();
        for (UUID bankId : commissions.banksWithUnsettled(end)) {
            if (settlements.find(bankId, month.toString()).isPresent()) {
                continue;
            }
            List<CreditCommission> lines = commissions.unsettled(bankId, end);
            if (lines.isEmpty()) {
                continue;
            }
            FinancingSettlement settlement = FinancingSettlement.issue(bankId, month, lines, now);
            settlements.persist(settlement);
            Bank bank = banks.findById(bankId);
            List<CommissionLine> detail = lines(lines);
            omniaBrain.reportSettlement(report(settlement, bank, detail));
            if (omniaBrain.enabled()) {
                settlement.markSent(now);
            }
            Log.infov("financing.settlement.issued bank={0} period={1} lines={2} total={3}", bankId, month,
                    lines.size(), settlement.getTotalAmount());
            result.add(view(settlement, bank, detail));
        }
        return result;
    }

    @Transactional
    @Audited
    public List<SettlementView> generateNow(String period) {
        return generate(period, Instant.now());
    }

    @Transactional
    public List<SettlementView> list(String period, UUID bankId) {
        if (period != null) {
            month(period);
        }
        Map<UUID, Bank> byId = banks.all().stream().collect(Collectors.toMap(Bank::getId, Function.identity()));
        return settlements.search(bankId, period).stream()
                .map(settlement -> view(settlement, byId.get(settlement.getBankId()), List.of())).toList();
    }

    @Transactional
    public SettlementView detail(UUID id) {
        FinancingSettlement settlement = find(id);
        return view(settlement, banks.findById(settlement.getBankId()), lines(commissions.forSettlement(id)));
    }

    @Transactional
    public String csv(UUID id) {
        return SettlementCsv.write(detail(id));
    }

    @Transactional
    @Audited
    public SettlementView reconcile(UUID id, String note) {
        FinancingSettlement settlement = find(id);
        try {
            settlement.reconcile(currentUser.email().orElse(String.valueOf(currentUser.id())), note, Instant.now());
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(FinancingErrorCodes.SETTLEMENT_ALREADY_RECONCILED, exception.getMessage());
        }
        return detail(id);
    }

    // ---------- bank portal ----------

    @Transactional
    public List<SettlementView> mine() {
        return list(null, catalogService.myBankId());
    }

    @Transactional
    public SettlementView myDetail(UUID id) {
        UUID bankId = catalogService.myBankId();
        if (!find(id).getBankId().equals(bankId)) {
            throw new NotFoundException(FinancingErrorCodes.SETTLEMENT_NOT_FOUND, "Settlement not found");
        }
        return detail(id);
    }

    @Transactional
    public String myCsv(UUID id) {
        return SettlementCsv.write(myDetail(id));
    }

    // ---------- internals ----------

    private FinancingSettlement find(UUID id) {
        return settlements.findByIdOptional(id)
                .orElseThrow(() -> new NotFoundException(FinancingErrorCodes.SETTLEMENT_NOT_FOUND,
                        "Settlement not found"));
    }

    private List<CommissionLine> lines(List<CreditCommission> lines) {
        if (lines.isEmpty()) {
            return List.of();
        }
        Map<UUID, CreditApplication> byId = applications
                .list("id in ?1", lines.stream().map(CreditCommission::getApplicationId).distinct().toList()).stream()
                .collect(Collectors.toMap(CreditApplication::getId, Function.identity()));
        return lines.stream().map(line -> {
            CreditApplication application = byId.get(line.getApplicationId());
            return new CommissionLine(line.getId(), line.getApplicationId(),
                    application == null ? null : application.getMotCode(),
                    application == null ? null : application.getVehicleTitle(), line.getAccruedAt(), line.getKind(),
                    line.getMode(), line.getBaseAmount(), line.getBaseCurrency(), line.getBaseUsd(),
                    line.getExchangeRate(), line.getRatePct(), line.getGrossAmount(), line.getAdvanceDeducted(),
                    line.getAmount());
        }).toList();
    }

    private static SettlementReport report(FinancingSettlement settlement, Bank bank, List<CommissionLine> lines) {
        return new SettlementReport(settlement.getId(), "FINANCING", settlement.getBankId(),
                bank == null ? null : bank.getName(), settlement.getPeriod(), settlement.getCurrency(),
                settlement.getTotalAmount(), lines.stream().map(line -> new SettlementLine(line.motCode(),
                        line.applicationId(), line.accruedAt(), line.mode().name(), line.kind().name(), line.baseUsd(),
                        line.advanceDeducted(), line.amount())).toList(),
                settlement.getGeneratedAt());
    }

    static SettlementView view(FinancingSettlement s, Bank bank, List<CommissionLine> lines) {
        return new SettlementView(s.getId(), s.getBankId(), bank == null ? null : bank.getName(), s.getPeriod(),
                s.getStatus(), s.getCurrency(), s.getTotalAmount(), s.getLineCount(), s.getGeneratedAt(),
                s.getSentAt(), s.getReconciledAt(), s.getReconciledBy(), s.getReconcileNote(), lines);
    }

    private static YearMonth month(String period) {
        try {
            return YearMonth.parse(period);
        } catch (DateTimeParseException | NullPointerException exception) {
            throw new BusinessRuleException(FinancingErrorCodes.SETTLEMENT_PERIOD_INVALID,
                    "The period must be YYYY-MM");
        }
    }
}
