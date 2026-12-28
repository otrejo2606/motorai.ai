package ai.motoria.financing.service;

import ai.motoria.financing.domain.BankAgreement;
import ai.motoria.financing.domain.CommissionKind;
import ai.motoria.financing.domain.CreditApplication;
import ai.motoria.financing.domain.CreditCommission;
import ai.motoria.financing.domain.ProductKind;
import ai.motoria.financing.domain.QualificationReason;
import ai.motoria.financing.domain.RemunerationMode;
import ai.motoria.financing.repository.BankAgreementRepository;
import ai.motoria.financing.repository.CreditCommissionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-estudio-crediticio D12: when the bank's remuneration is accrued, and how much. */
class CommissionServiceTest {

    private static final Instant SENT = Instant.parse("2026-11-03T15:00:00Z");
    private final BankAgreementRepository agreements = mock(BankAgreementRepository.class);
    private final CreditCommissionRepository commissions = mock(CreditCommissionRepository.class);
    private CommissionService service;

    @BeforeEach
    void setUp() {
        service = new CommissionService();
        service.agreements = agreements;
        service.commissions = commissions;
        ExchangeRate rate = new ExchangeRate();
        rate.colonesPerDollar = new BigDecimal("500.00");
        service.exchangeRate = rate;
        when(commissions.accruedFor(any())).thenReturn(BigDecimal.ZERO);
    }

    private BankAgreement agreement(CreditApplication application, RemunerationMode mode) {
        BankAgreement agreement = BankAgreement.create(application.getBankId(), new BankAgreement.Terms(mode,
                new BigDecimal("25"), new BigDecimal("0.85"), new BigDecimal("1.00"), new BigDecimal("100"),
                new BigDecimal("500"), 30, 7, LocalDate.of(2026, 1, 1), null, Instant.parse("2026-01-01T00:00:00Z"),
                true, null, null), new BigDecimal("20"));
        when(agreements.forBank(application.getBankId())).thenReturn(Optional.of(agreement));
        return agreement;
    }

    private static CreditApplication application(String currency, List<QualificationReason> reasons, ProductKind kind) {
        CreditApplication application = CreditApplication.send(new CreditApplication.Snapshot(UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "Toyota RAV4 2019", 2019, currency,
                new BigDecimal("12500000"), new BigDecimal("2500000"), 60, new BigDecimal("9.95"),
                new BigDecimal("212000"), new BigDecimal("1500000"), new BigDecimal("500000"), BigDecimal.ZERO,
                ai.motoria.financing.domain.EmploymentType.SALARIED, 36, new BigDecimal("14"),
                ai.motoria.financing.domain.CapacityResult.FITS, 2));
        application.qualify("MOT-AB2CD", kind, reasons, Duration.ofDays(30), SENT);
        return application;
    }

    private CreditCommission accepted(CreditApplication application, Instant at) {
        application.acceptLead(UUID.randomUUID(), at);
        return service.onAccept(application, at).orElse(null);
    }

    @Test
    void perRequestAccruesTheFeeWhenTheBankAccepts() {
        CreditApplication application = application("CRC", List.of(), ProductKind.LOAN);
        agreement(application, RemunerationMode.PER_REQUEST);
        CreditCommission commission = accepted(application, SENT.plus(Duration.ofDays(2)));
        assertEquals(CommissionKind.REQUEST_FEE, commission.getKind());
        assertEquals(new BigDecimal("25.00"), commission.getAmount());
        assertEquals("2026-11", commission.getPeriod());
        verify(commissions).persist(commission);
    }

    @Test
    void anAcceptanceAfterTheWindowAccruesNothing() {
        CreditApplication application = application("CRC", List.of(), ProductKind.LOAN);
        agreement(application, RemunerationMode.PER_REQUEST);
        assertEquals(null, accepted(application, SENT.plus(Duration.ofDays(30)).plusSeconds(1)));
        verify(commissions, never()).persist(any(CreditCommission.class));
    }

    @Test
    void withoutAPayableAgreementNothingIsAccrued() {
        CreditApplication application = application("CRC", List.of(), ProductKind.LOAN);
        when(agreements.forBank(application.getBankId())).thenReturn(Optional.empty());
        assertEquals(null, accepted(application, SENT.plusSeconds(60)));
    }

    @Test
    void aFeeIsAccruedOnlyOncePerRequest() {
        CreditApplication application = application("CRC", List.of(), ProductKind.LOAN);
        agreement(application, RemunerationMode.PER_REQUEST);
        when(commissions.exists(application.getId(), CommissionKind.REQUEST_FEE)).thenReturn(true);
        assertEquals(null, accepted(application, SENT.plusSeconds(60)));
    }

    @Test
    void perDisbursementConvertsColonesToDollarsAndKeepsTheRate() {
        CreditApplication application = application("CRC", List.of(), ProductKind.LOAN);
        agreement(application, RemunerationMode.PER_DISBURSEMENT);
        application.formalize(new BigDecimal("10000000"), LocalDate.of(2026, 11, 20), false, UUID.randomUUID(),
                SENT.plus(Duration.ofDays(17)));
        CreditCommission commission = service.onFormalize(application, SENT.plus(Duration.ofDays(17))).orElseThrow();
        assertEquals(CommissionKind.DISBURSEMENT_FEE, commission.getKind());
        assertEquals(new BigDecimal("20000.00"), commission.getBaseUsd());
        assertEquals(new BigDecimal("500.00"), commission.getExchangeRate());
        assertEquals(new BigDecimal("170.00"), commission.getAmount());
    }

    @Test
    void aFormalizationAfterTheWindowAccruesNothing() {
        CreditApplication application = application("USD", List.of(), ProductKind.LOAN);
        agreement(application, RemunerationMode.PER_DISBURSEMENT);
        application.formalize(new BigDecimal("20000"), LocalDate.of(2026, 12, 4), false, UUID.randomUUID(),
                SENT.plus(Duration.ofDays(31)));
        assertTrue(service.onFormalize(application, SENT.plus(Duration.ofDays(31))).isEmpty(),
                "formalized on Dec 4, the window ended on Dec 3");
    }

    @Test
    void theLastDayOfTheWindowStillCounts() {
        CreditApplication application = application("USD", List.of(), ProductKind.LOAN);
        agreement(application, RemunerationMode.PER_DISBURSEMENT);
        application.formalize(new BigDecimal("20000"), LocalDate.of(2026, 12, 3), false, UUID.randomUUID(),
                SENT.plus(Duration.ofDays(31)));
        assertEquals(new BigDecimal("170.00"),
                service.onFormalize(application, SENT.plus(Duration.ofDays(31))).orElseThrow().getAmount());
    }

    @Test
    void anAdvanceOfTheSameRequestIsDiscounted() {
        CreditApplication application = application("USD", List.of(), ProductKind.LOAN);
        agreement(application, RemunerationMode.PER_DISBURSEMENT);
        when(commissions.accruedFor(application.getId())).thenReturn(new BigDecimal("25.00"));
        application.formalize(new BigDecimal("20000"), LocalDate.of(2026, 11, 10), false, UUID.randomUUID(),
                SENT.plus(Duration.ofDays(7)));
        CreditCommission commission = service.onFormalize(application, SENT.plus(Duration.ofDays(7))).orElseThrow();
        assertEquals(new BigDecimal("170.00"), commission.getGrossAmount());
        assertEquals(new BigDecimal("25.00"), commission.getAdvanceDeducted());
        assertEquals(new BigDecimal("145.00"), commission.getAmount());
    }

    @Test
    void aLeasingUsesTheLeasingPercentage() {
        CreditApplication application = application("USD", List.of(), ProductKind.LEASING);
        agreement(application, RemunerationMode.PER_DISBURSEMENT);
        application.formalize(new BigDecimal("30000"), LocalDate.of(2026, 11, 10), false, UUID.randomUUID(),
                SENT.plus(Duration.ofDays(7)));
        CreditCommission commission = service.onFormalize(application, SENT.plus(Duration.ofDays(7))).orElseThrow();
        assertEquals(CommissionKind.LEASING_FEE, commission.getKind());
        assertEquals(new BigDecimal("300.00"), commission.getAmount());
    }

    @Test
    void aDuplicateOrAPriorContactIsNeverPaid() {
        CreditApplication duplicate = application("USD", List.of(QualificationReason.DUPLICATE), ProductKind.LOAN);
        agreement(duplicate, RemunerationMode.PER_DISBURSEMENT);
        duplicate.formalize(new BigDecimal("20000"), LocalDate.of(2026, 11, 10), false, UUID.randomUUID(),
                SENT.plus(Duration.ofDays(7)));
        assertTrue(service.onFormalize(duplicate, SENT.plus(Duration.ofDays(7))).isEmpty());

        CreditApplication prior = application("USD", List.of(), ProductKind.LOAN);
        agreement(prior, RemunerationMode.PER_DISBURSEMENT);
        prior.markPriorContact("Ya era cliente", "https://banco.demo/crm/7", 7, UUID.randomUUID(),
                SENT.plus(Duration.ofDays(1)));
        prior.formalize(new BigDecimal("20000"), LocalDate.of(2026, 11, 10), false, UUID.randomUUID(),
                SENT.plus(Duration.ofDays(7)));
        assertTrue(service.onFormalize(prior, SENT.plus(Duration.ofDays(7))).isEmpty());
        verify(commissions, never()).persist(any(CreditCommission.class));
    }

    @Test
    void aRejectedRequestIsNotPaidEvenIfFormalized() {
        CreditApplication application = application("USD", List.of(), ProductKind.LOAN);
        agreement(application, RemunerationMode.PER_DISBURSEMENT);
        application.rejectLead("Sin prima disponible", UUID.randomUUID(), SENT.plusSeconds(60));
        application.formalize(new BigDecimal("20000"), LocalDate.of(2026, 11, 10), false, UUID.randomUUID(),
                SENT.plus(Duration.ofDays(7)));
        assertTrue(service.onFormalize(application, SENT.plus(Duration.ofDays(7))).isEmpty());
        verify(commissions, never()).exists(eq(application.getId()), any());
    }
}
