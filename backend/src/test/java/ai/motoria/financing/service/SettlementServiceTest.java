package ai.motoria.financing.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.port.OmniaBrainEventsPort;
import ai.motoria.common.port.OmniaBrainEventsPort.SettlementReport;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.financing.domain.Bank;
import ai.motoria.financing.domain.BankAgreement;
import ai.motoria.financing.domain.CapacityResult;
import ai.motoria.financing.domain.CommissionCalculator;
import ai.motoria.financing.domain.CommissionKind;
import ai.motoria.financing.domain.CreditApplication;
import ai.motoria.financing.domain.CreditCommission;
import ai.motoria.financing.domain.EmploymentType;
import ai.motoria.financing.domain.FinancingSettlement;
import ai.motoria.financing.domain.ProductKind;
import ai.motoria.financing.domain.RemunerationMode;
import ai.motoria.financing.domain.SettlementStatus;
import ai.motoria.financing.dto.RemunerationViews.SettlementView;
import ai.motoria.financing.repository.BankRepository;
import ai.motoria.financing.repository.CreditApplicationRepository;
import ai.motoria.financing.repository.CreditCommissionRepository;
import ai.motoria.financing.repository.FinancingSettlementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-estudio-crediticio D13: the monthly settlement per bank, sent to OmniaBrain, its CSV and its reconciliation. */
class SettlementServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T12:45:00Z");
    private static final Instant END_OF_NOVEMBER = YearMonth.of(2026, 11).plusMonths(1).atDay(1)
            .atStartOfDay(BankAgreement.ZONE).toInstant();
    private final FinancingSettlementRepository settlements = mock(FinancingSettlementRepository.class);
    private final CreditCommissionRepository commissions = mock(CreditCommissionRepository.class);
    private final CreditApplicationRepository applications = mock(CreditApplicationRepository.class);
    private final BankRepository banks = mock(BankRepository.class);
    private final OmniaBrainEventsPort omniaBrain = mock(OmniaBrainEventsPort.class);
    private final Bank aurora = Bank.register("Banco Aurora (demo)", null, null);
    private final Bank cordillera = Bank.register("Financiera Cordillera (demo)", null, null);
    private SettlementService service;

    @BeforeEach
    void setUp() {
        service = new SettlementService();
        service.settlements = settlements;
        service.commissions = commissions;
        service.applications = applications;
        service.banks = banks;
        service.omniaBrain = omniaBrain;
        service.currentUser = mock(CurrentUser.class);
        when(service.currentUser.email()).thenReturn(Optional.of("backoffice@motoria.demo"));
        when(banks.findById(aurora.getId())).thenReturn(aurora);
        when(banks.findById(cordillera.getId())).thenReturn(cordillera);
        when(settlements.find(any(), anyString())).thenReturn(Optional.empty());
        when(omniaBrain.enabled()).thenReturn(true);
    }

    private CreditCommission line(Bank bank, String code, RemunerationMode mode, String amount, String advance,
                                  Instant at) {
        CreditApplication application = CreditApplication.send(new CreditApplication.Snapshot(UUID.randomUUID(),
                UUID.randomUUID(), bank.getId(), UUID.randomUUID(), "Mazda 6, 2013", 2013, "USD",
                new BigDecimal("20000"), new BigDecimal("4000"), 60, new BigDecimal("8"), new BigDecimal("324"),
                new BigDecimal("3000"), new BigDecimal("900"), BigDecimal.ZERO, EmploymentType.SALARIED, 24,
                new BigDecimal("10"), CapacityResult.FITS, 2));
        application.qualify(code, ProductKind.LOAN, List.of(), Duration.ofDays(30), at);
        BankAgreement agreement = BankAgreement.create(bank.getId(), new BankAgreement.Terms(mode,
                new BigDecimal("25"), new BigDecimal("0.85"), BigDecimal.ONE, new BigDecimal("100"),
                new BigDecimal("500"), 30, 7, LocalDate.of(2026, 1, 1), null, at, true, null, null), BigDecimal.TEN);
        CommissionKind kind = mode == RemunerationMode.PER_REQUEST ? CommissionKind.REQUEST_FEE
                : CommissionKind.DISBURSEMENT_FEE;
        BigDecimal deducted = advance == null ? BigDecimal.ZERO : new BigDecimal(advance);
        CreditCommission commission = CreditCommission.accrue(application, agreement, new CommissionCalculator.Accrual(
                kind, null, new BigDecimal(amount).add(deducted), deducted, new BigDecimal(amount)), null, at);
        when(applications.list(eq("id in ?1"), any(Object[].class))).thenAnswer(invocation -> List.of(application));
        return commission;
    }

    @Test
    void itGroupsByBankWhatWasAccruedLastMonthAndSendsItToOmniaBrain() {
        CreditCommission a1 = line(aurora, "MOT-AUR7K", RemunerationMode.PER_DISBURSEMENT, "200.30", null,
                Instant.parse("2026-11-20T15:00:00Z"));
        CreditCommission a2 = line(aurora, "MOT-AUR8M", RemunerationMode.PER_DISBURSEMENT, "145.00", "25.00",
                Instant.parse("2026-11-28T15:00:00Z"));
        CreditCommission c1 = line(cordillera, "MOT-CRD2B", RemunerationMode.PER_REQUEST, "25.00", null,
                Instant.parse("2026-11-05T15:00:00Z"));
        when(commissions.banksWithUnsettled(END_OF_NOVEMBER)).thenReturn(List.of(aurora.getId(), cordillera.getId()));
        when(commissions.unsettled(aurora.getId(), END_OF_NOVEMBER)).thenReturn(List.of(a1, a2));
        when(commissions.unsettled(cordillera.getId(), END_OF_NOVEMBER)).thenReturn(List.of(c1));

        List<SettlementView> issued = service.generate("2026-11", NOW);

        assertEquals(2, issued.size());
        SettlementView first = issued.get(0);
        assertEquals("Banco Aurora (demo)", first.bankName());
        assertEquals(new BigDecimal("345.30"), first.totalAmount());
        assertEquals(2, first.lineCount());
        assertEquals(SettlementStatus.ISSUED, first.status());
        assertEquals(NOW, first.sentAt());
        assertEquals(first.id(), a1.getSettlementId());
        assertEquals(first.id(), a2.getSettlementId());
        assertEquals(new BigDecimal("25.00"), issued.get(1).totalAmount());
        ArgumentCaptor<SettlementReport> report = ArgumentCaptor.forClass(SettlementReport.class);
        verify(omniaBrain, org.mockito.Mockito.times(2)).reportSettlement(report.capture());
        SettlementReport aurorasReport = report.getAllValues().get(0);
        assertEquals("2026-11", aurorasReport.period());
        assertEquals("FINANCING", aurorasReport.product());
        assertEquals(2, aurorasReport.lines().size());
        assertEquals(new BigDecimal("25.00"), aurorasReport.lines().get(1).advanceDeducted());
        verify(settlements, org.mockito.Mockito.times(2)).persist(any(FinancingSettlement.class));
    }

    @Test
    void aBankAlreadySettledForTheMonthIsLeftAsItIs() {
        CreditCommission late = line(aurora, "MOT-AUR9N", RemunerationMode.PER_REQUEST, "25.00", null,
                Instant.parse("2026-11-29T15:00:00Z"));
        FinancingSettlement existing = FinancingSettlement.issue(aurora.getId(), YearMonth.of(2026, 11),
                List.of(line(aurora, "MOT-AUR2P", RemunerationMode.PER_REQUEST, "25.00", null,
                        Instant.parse("2026-11-02T15:00:00Z"))), NOW);
        when(commissions.banksWithUnsettled(END_OF_NOVEMBER)).thenReturn(List.of(aurora.getId()));
        when(commissions.unsettled(aurora.getId(), END_OF_NOVEMBER)).thenReturn(List.of(late));
        when(settlements.find(aurora.getId(), "2026-11")).thenReturn(Optional.of(existing));

        assertEquals(List.of(), service.generate("2026-11", NOW));
        assertNull(late.getSettlementId(), "it goes in the next settlement");
        verify(omniaBrain, never()).reportSettlement(any());
    }

    @Test
    void whatWasAccruedAfterAClosedSettlementGoesInTheNextMonth() {
        // November was already settled for Aurora; a line accrued on November 30 that was left out goes into December
        // together with what December accrued.
        CreditCommission late = line(aurora, "MOT-AUR9N", RemunerationMode.PER_REQUEST, "25.00", null,
                Instant.parse("2026-11-30T20:00:00Z"));
        CreditCommission december = line(aurora, "MOT-AUR3Q", RemunerationMode.PER_REQUEST, "25.00", null,
                Instant.parse("2026-12-10T15:00:00Z"));
        Instant endOfDecember = YearMonth.of(2026, 12).plusMonths(1).atDay(1).atStartOfDay(BankAgreement.ZONE)
                .toInstant();
        when(commissions.banksWithUnsettled(endOfDecember)).thenReturn(List.of(aurora.getId()));
        when(commissions.unsettled(aurora.getId(), endOfDecember)).thenReturn(List.of(late, december));

        List<SettlementView> issued = service.generate("2026-12", Instant.parse("2027-01-01T12:45:00Z"));

        assertEquals(1, issued.size());
        assertEquals("2026-12", issued.get(0).period());
        assertEquals(new BigDecimal("50.00"), issued.get(0).totalAmount());
        assertEquals(issued.get(0).id(), late.getSettlementId());
    }

    @Test
    void withOmniaBrainDisabledTheSettlementIsIssuedButNotMarkedSent() {
        when(omniaBrain.enabled()).thenReturn(false);
        CreditCommission c1 = line(cordillera, "MOT-CRD2B", RemunerationMode.PER_REQUEST, "25.00", null,
                Instant.parse("2026-11-05T15:00:00Z"));
        when(commissions.banksWithUnsettled(END_OF_NOVEMBER)).thenReturn(List.of(cordillera.getId()));
        when(commissions.unsettled(cordillera.getId(), END_OF_NOVEMBER)).thenReturn(List.of(c1));
        SettlementView view = service.generate("2026-11", NOW).get(0);
        assertNull(view.sentAt());
    }

    @Test
    void onlyAClosedMonthCanBeSettled() {
        assertThrows(BusinessRuleException.class, () -> service.generate("2026-12", NOW));
        assertThrows(BusinessRuleException.class, () -> service.generate("2026-13", NOW));
        assertThrows(BusinessRuleException.class, () -> service.generate("noviembre", NOW));
    }

    @Test
    void theCsvHasOneRowPerRequestAndTheTotal() {
        CreditCommission a1 = line(aurora, "MOT-AUR7K", RemunerationMode.PER_DISBURSEMENT, "200.30", null,
                Instant.parse("2026-11-20T15:00:00Z"));
        FinancingSettlement settlement = FinancingSettlement.issue(aurora.getId(), YearMonth.of(2026, 11),
                List.of(a1), NOW);
        when(settlements.findByIdOptional(settlement.getId())).thenReturn(Optional.of(settlement));
        when(commissions.forSettlement(settlement.getId())).thenReturn(List.of(a1));

        String csv = service.csv(settlement.getId());

        String[] rows = csv.split("\n");
        assertEquals("\uFEFF" + SettlementCsv.HEADER, rows[0]);
        assertTrue(rows[1].startsWith("MOT-AUR7K,2026-11-20,PER_DISBURSEMENT,DISBURSEMENT_FEE,\"Mazda 6, 2013\","),
                rows[1]);
        assertTrue(rows[1].endsWith(",200.30"));
        assertEquals("TOTAL,2026-11,,,Banco Aurora (demo),,,,,,,,200.30", rows[2]);
    }

    @Test
    void aCellNeverStartsAFormula() {
        assertEquals("\"'=HYPERLINK(1)\"", SettlementCsv.cell("=HYPERLINK(1)"));
        // Audit B2: tab and CR starts, line breaks and control characters.
        assertEquals("\"'\t=1+1\"", SettlementCsv.cell("\t=1+1"));
        assertEquals("\"Mazda\r6\"", SettlementCsv.cell("Mazda\r6"));
        assertEquals("Mazda6", SettlementCsv.cell("Mazda\u00016"));
    }

    @Test
    void reconciledOnce() {
        CreditCommission a1 = line(aurora, "MOT-AUR7K", RemunerationMode.PER_REQUEST, "25.00", null,
                Instant.parse("2026-11-20T15:00:00Z"));
        FinancingSettlement settlement = FinancingSettlement.issue(aurora.getId(), YearMonth.of(2026, 11),
                List.of(a1), NOW);
        when(settlements.findByIdOptional(settlement.getId())).thenReturn(Optional.of(settlement));
        when(commissions.forSettlement(settlement.getId())).thenReturn(List.of(a1));
        SettlementView view = service.reconcile(settlement.getId(), "Confirmada por el banco");
        assertEquals(SettlementStatus.RECONCILED, view.status());
        assertEquals("backoffice@motoria.demo", view.reconciledBy());
        assertNotNull(view.reconciledAt());
        assertThrows(InvalidStateException.class, () -> service.reconcile(settlement.getId(), null));
    }
}
