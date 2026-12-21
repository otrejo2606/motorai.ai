package ai.motoria.financing.service;

import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserContactSnapshot;
import ai.motoria.financing.domain.CapacityResult;
import ai.motoria.financing.domain.CreditApplication;
import ai.motoria.financing.domain.EmploymentType;
import ai.motoria.financing.domain.LeadStatus;
import ai.motoria.financing.domain.LoanProduct;
import ai.motoria.financing.domain.LoanTerms;
import ai.motoria.financing.domain.ProductKind;
import ai.motoria.financing.domain.QualificationReason;
import ai.motoria.financing.domain.RateType;
import ai.motoria.financing.repository.BankAgreementRepository;
import ai.motoria.financing.repository.CreditApplicationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** add-estudio-crediticio D9: the qualification when a request is sent, with the window of the agreement. */
class LeadQualifierTest {

    private final CreditApplicationRepository applications = mock(CreditApplicationRepository.class);
    private final BankAgreementRepository agreements = mock(BankAgreementRepository.class);
    private final UserContactPort contacts = mock(UserContactPort.class);
    private LeadQualifier qualifier;
    private CreditApplication application;
    private LoanProduct leasing;

    @BeforeEach
    void setUp() {
        qualifier = new LeadQualifier();
        qualifier.applications = applications;
        qualifier.agreements = agreements;
        qualifier.userContactPort = contacts;
        FinancingSettings settings = new FinancingSettings();
        settings.attributionDays = 30;
        settings.priorContactDays = 7;
        qualifier.settings = settings;
        application = CreditApplication.send(new CreditApplication.Snapshot(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), "Honda Civic 2013", 2013, "CRC", new BigDecimal("8700000"),
                new BigDecimal("1700000"), 60, new BigDecimal("10.5"), new BigDecimal("150457.30"),
                new BigDecimal("1450000"), new BigDecimal("520000"), BigDecimal.ZERO, EmploymentType.SALARIED, 48,
                new BigDecimal("10.4"), CapacityResult.FITS, 2));
        leasing = LoanProduct.create(application.getBankId(), new LoanTerms("Leasing", "CRC", new BigDecimal("10.5"),
                RateType.FIXED, new BigDecimal("15"), 24, 72, new BigDecimal("40"), BigDecimal.ZERO, null, null, null,
                null, true, null, ProductKind.LEASING));
        when(agreements.forBank(any())).thenReturn(Optional.empty());
        when(applications.codeTaken(anyString())).thenReturn(false);
        when(contacts.findContact(application.getBuyerId())).thenReturn(Optional.of(
                new UserContactSnapshot(application.getBuyerId(), "Laura", "+50688880000", "l@demo")));
    }

    @Test
    void aCompleteRequestIsQualifiedWithItsCodeAndWindow() {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        List<QualificationReason> reasons = qualifier.qualify(application, leasing, 2, true, now);
        assertEquals(List.of(), reasons);
        assertEquals(LeadStatus.PENDING, application.getLeadStatus());
        assertEquals(ProductKind.LEASING, application.getProductKind());
        assertTrue(application.getMotCode().matches("^MOT-[23456789A-HJ-NP-Z]{5}$"));
        assertEquals(now.plus(Duration.ofDays(30)), application.getAttributionUntil());
    }

    @Test
    void theSameBuyerCarAndBankInsideTheWindowIsADuplicate() {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        when(applications.sentSince(eq(application.getBuyerId()), eq(application.getListingId()),
                eq(application.getBankId()), eq(now.minus(Duration.ofDays(30))))).thenReturn(true);
        assertEquals(List.of(QualificationReason.DUPLICATE), qualifier.qualify(application, leasing, 2, true, now));
        assertEquals(LeadStatus.NOT_QUALIFIED, application.getLeadStatus());
    }

    @Test
    void anInvalidPhoneExcludesTheRequest() {
        when(contacts.findContact(application.getBuyerId())).thenReturn(Optional.of(
                new UserContactSnapshot(application.getBuyerId(), "Laura", "12345", "l@demo")));
        assertEquals(List.of(QualificationReason.INVALID_PHONE),
                qualifier.qualify(application, leasing, 2, true, Instant.now()));
    }
}
