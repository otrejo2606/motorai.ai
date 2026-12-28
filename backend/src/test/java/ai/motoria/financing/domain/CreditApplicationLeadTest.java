package ai.motoria.financing.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-estudio-crediticio D9, D11: the request as a lead for the bank. */
class CreditApplicationLeadTest {

    static final Instant SENT = Instant.parse("2026-11-03T15:00:00Z");

    static CreditApplication sent(List<QualificationReason> reasons, ProductKind kind) {
        CreditApplication application = CreditApplication.send(new CreditApplication.Snapshot(UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "Toyota RAV4 2019", 2019, "USD",
                new BigDecimal("25000"), new BigDecimal("5000"), 60, new BigDecimal("7.5"), new BigDecimal("400.76"),
                new BigDecimal("3000"), new BigDecimal("1000"), BigDecimal.ZERO, EmploymentType.SALARIED, 36,
                new BigDecimal("13.36"), CapacityResult.FITS, 2));
        application.qualify("MOT-AB2CD", kind, reasons, Duration.ofDays(30), SENT);
        return application;
    }

    @Test
    void aQualifiedRequestWaitsForTheBank() {
        CreditApplication application = sent(List.of(), ProductKind.LOAN);
        assertTrue(application.isQualified());
        assertEquals(LeadStatus.PENDING, application.getLeadStatus());
        assertEquals(SENT.plus(Duration.ofDays(30)), application.getAttributionUntil());
        assertTrue(application.withinWindow(SENT.plus(Duration.ofDays(30))));
        assertFalse(application.withinWindow(SENT.plus(Duration.ofDays(30)).plusSeconds(1)));
    }

    @Test
    void aNotQualifiedRequestCannotBeAccepted() {
        CreditApplication application = sent(List.of(QualificationReason.INVALID_PHONE), ProductKind.LOAN);
        assertEquals(LeadStatus.NOT_QUALIFIED, application.getLeadStatus());
        assertEquals(List.of(QualificationReason.INVALID_PHONE), application.qualificationReasons());
        assertThrows(IllegalStateException.class, () -> application.acceptLead(UUID.randomUUID(), SENT));
    }

    @Test
    void theBankAcceptsOrRejectsWithAReason() {
        CreditApplication accepted = sent(List.of(), ProductKind.LOAN);
        accepted.acceptLead(UUID.randomUUID(), SENT.plusSeconds(60));
        assertEquals(LeadStatus.ACCEPTED, accepted.getLeadStatus());
        assertThrows(IllegalStateException.class, () -> accepted.rejectLead("x", UUID.randomUUID(), SENT));

        CreditApplication rejected = sent(List.of(), ProductKind.LOAN);
        assertThrows(IllegalArgumentException.class, () -> rejected.rejectLead(" ", UUID.randomUUID(), SENT));
        rejected.rejectLead("La persona no tiene la prima", UUID.randomUUID(), SENT);
        assertEquals(LeadStatus.REJECTED, rejected.getLeadStatus());
        assertEquals("La persona no tiene la prima", rejected.getLeadNote());
    }

    @Test
    void aPriorContactNeedsNoteAndEvidenceWithinTheDays() {
        CreditApplication application = sent(List.of(), ProductKind.LOAN);
        assertThrows(IllegalArgumentException.class, () -> application.markPriorContact("Ya era cliente", null, 7,
                UUID.randomUUID(), SENT.plus(Duration.ofDays(1))));
        assertThrows(IllegalStateException.class, () -> application.markPriorContact("Ya era cliente",
                "https://banco.demo/crm/1", 7, UUID.randomUUID(), SENT.plus(Duration.ofDays(7)).plusSeconds(1)),
                "after the days of the agreement");
        application.markPriorContact("Ya era cliente", "https://banco.demo/crm/1", 7, UUID.randomUUID(),
                SENT.plus(Duration.ofDays(7)));
        assertFalse(application.isQualified());
        assertEquals(LeadStatus.NOT_QUALIFIED, application.getLeadStatus());
        assertEquals(List.of(QualificationReason.PRIOR_CONTACT), application.qualificationReasons());
    }

    @Test
    void aPriorContactIsReportedBeforeAccepting() {
        CreditApplication application = sent(List.of(), ProductKind.LOAN);
        application.acceptLead(UUID.randomUUID(), SENT);
        assertThrows(IllegalStateException.class, () -> application.markPriorContact("Ya era cliente",
                "https://banco.demo/crm/1", 7, UUID.randomUUID(), SENT.plusSeconds(10)));
    }

    @Test
    void formalizingAPendingQualifiedRequestAcceptsIt() {
        CreditApplication application = sent(List.of(), ProductKind.LOAN);
        assertTrue(application.formalize(new BigDecimal("19000"), LocalDate.of(2026, 11, 20), true, UUID.randomUUID(),
                SENT.plus(Duration.ofDays(17))));
        assertEquals(CreditApplicationStatus.FORMALIZED, application.getStatus());
        assertEquals(LeadStatus.ACCEPTED, application.getLeadStatus());
        assertTrue(application.isIncludesInsurance());
        assertFalse(application.getStatus().isOpen());
        assertThrows(IllegalStateException.class, () -> application.cancel(null, SENT));
        assertThrows(IllegalStateException.class, () -> application.withdraw(SENT));
    }

    @Test
    void theBankCanCancelAnOpenRequest() {
        CreditApplication application = sent(List.of(), ProductKind.LOAN);
        application.cancel("La persona desistió", SENT.plus(Duration.ofDays(2)));
        assertEquals(CreditApplicationStatus.CANCELLED, application.getStatus());
        assertThrows(IllegalStateException.class, () -> application.formalize(BigDecimal.TEN, LocalDate.of(2026, 11, 5),
                false, UUID.randomUUID(), SENT));
    }

    @Test
    void aFormalizationNeedsAmountAndDate() {
        CreditApplication application = sent(List.of(), ProductKind.LOAN);
        assertThrows(IllegalArgumentException.class, () -> application.formalize(BigDecimal.ZERO,
                LocalDate.of(2026, 11, 5), false, UUID.randomUUID(), SENT));
        assertThrows(IllegalArgumentException.class, () -> application.formalize(BigDecimal.TEN, null, false,
                UUID.randomUUID(), SENT));
    }
}
