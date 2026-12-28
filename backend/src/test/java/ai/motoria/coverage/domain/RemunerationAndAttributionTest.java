package ai.motoria.coverage.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-respaldo-aliados D5 and D6: remuneration from the agreement only, advance deduction, window and compliance. */
class RemunerationAndAttributionTest {

    private static final Instant NOW = Instant.parse("2026-12-20T15:00:00Z");

    private static List<RemunerationCalculator.Rule> rules(RemunerationRule... rules) {
        return java.util.Arrays.stream(rules).map(RemunerationRule::toRule).toList();
    }

    @Test
    void closingDiscountsTheContactAlreadyRecognized() {
        // Spec scenario: USD 20 per qualified contact and 1 % of the disbursement (100-500).
        List<RemunerationCalculator.Rule> rules = rules(
                RemunerationRule.fixed(RuleEvent.QUALIFIED_CONTACT, new BigDecimal("20")),
                RemunerationRule.percent(RuleEvent.CLOSING, BigDecimal.ONE, new BigDecimal("100"), new BigDecimal("500"),
                        true));
        BigDecimal contact = RemunerationCalculator.contact(rules, RuleEvent.QUALIFIED_CONTACT);
        assertEquals(new BigDecimal("20.00"), contact);
        assertEquals(new BigDecimal("130.00"), RemunerationCalculator.closing(rules, new BigDecimal("15000"), contact));
        assertEquals(new BigDecimal("80.00"), RemunerationCalculator.closing(rules, new BigDecimal("2000"), contact),
                "the minimum applies before the deduction");
        assertEquals(new BigDecimal("480.00"), RemunerationCalculator.closing(rules, new BigDecimal("90000"), contact),
                "the maximum applies before the deduction");
    }

    @Test
    void withoutDeductionTheFullPercentageIsPaidAndNeverBelowZero() {
        List<RemunerationCalculator.Rule> premium = rules(
                RemunerationRule.percent(RuleEvent.CLOSING, new BigDecimal("12.5"), null, null, false));
        assertEquals(new BigDecimal("50.00"), RemunerationCalculator.closing(premium, new BigDecimal("400"),
                new BigDecimal("15")));
        List<RemunerationCalculator.Rule> tiny = rules(
                RemunerationRule.percent(RuleEvent.CLOSING, BigDecimal.ONE, null, null, true));
        assertEquals(new BigDecimal("0.00"), RemunerationCalculator.closing(tiny, new BigDecimal("100"),
                new BigDecimal("20")));
        assertEquals(new BigDecimal("0.00"), RemunerationCalculator.contact(premium, RuleEvent.BASIC_CONTACT),
                "no rule, no remuneration");
        List<RemunerationCalculator.Rule> renewal = rules(
                RemunerationRule.percent(RuleEvent.RENEWAL, new BigDecimal("7.5"), null, null, false));
        assertEquals(new BigDecimal("30.00"), RemunerationCalculator.renewal(renewal, new BigDecimal("400")));
    }

    private static Agreement agreement(CoverageProduct product, boolean signed, boolean compliance) {
        Agreement agreement = Agreement.create(UUID.randomUUID(), product, LocalDate.of(2026, 12, 1), "USD");
        if (signed) {
            agreement.sign(NOW.minus(Duration.ofDays(10)));
        }
        if (compliance) {
            agreement.approveCompliance(NOW.minus(Duration.ofDays(5)));
        }
        return agreement;
    }

    @Test
    void insuranceRulesNeedTheComplianceApproval() {
        Instant until = NOW.plus(Duration.ofDays(30));
        assertEquals(AttributionPolicy.Reason.COMPLIANCE_PENDING, AttributionPolicy.evaluate(until, NOW, false, false,
                agreement(CoverageProduct.INSURANCE, true, false)).reason());
        assertTrue(AttributionPolicy.evaluate(until, NOW, false, false,
                agreement(CoverageProduct.INSURANCE, true, true)).attributable());
        assertTrue(AttributionPolicy.evaluate(until, NOW, false, false,
                agreement(CoverageProduct.FINANCING, true, false)).attributable(), "only insurance needs it");
        assertEquals(AttributionPolicy.Reason.NO_AGREEMENT, AttributionPolicy.evaluate(until, NOW, false, false,
                agreement(CoverageProduct.FINANCING, false, false)).reason(), "nothing without the signature");
        assertEquals(AttributionPolicy.Reason.NO_AGREEMENT,
                AttributionPolicy.evaluate(until, NOW, false, false, null).reason());
    }

    @Test
    void closingOutsideTheWindowPriorCustomersAndDuplicatesAreNotAttributable() {
        Agreement agreement = agreement(CoverageProduct.FINANCING, true, false);
        Instant created = NOW.minus(Duration.ofDays(40));
        Instant until = created.plus(Duration.ofDays(30));
        AttributionPolicy.Decision late = AttributionPolicy.evaluate(until, NOW, false, false, agreement);
        assertFalse(late.attributable(), "issued 40 days after the request with a 30-day window");
        assertEquals(AttributionPolicy.Reason.OUTSIDE_WINDOW, late.reason());
        assertEquals(AttributionPolicy.Reason.PRIOR_CUSTOMER, AttributionPolicy.evaluate(NOW.plusSeconds(60), NOW, true,
                false, agreement).reason());
        assertEquals(AttributionPolicy.Reason.DUPLICATE, AttributionPolicy.evaluate(NOW.plusSeconds(60), NOW, false,
                true, agreement).reason());
    }

    @Test
    void agreementValidityFollowsTheCostaRicaCalendar() {
        Agreement agreement = agreement(CoverageProduct.WARRANTY, true, false);
        agreement.validity(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
        assertTrue(agreement.inForceAt(Instant.parse("2027-01-01T05:00:00Z")), "still 31 December in Costa Rica");
        assertFalse(agreement.inForceAt(Instant.parse("2027-01-01T07:00:00Z")));
        agreement.setActive(false);
        assertFalse(agreement.inForceAt(NOW));
    }

    @Test
    void reconciliationAddsAttributableLinesAndSubtractsAnnulments() {
        PartnerRequest request = ProductFlowTest.request(CoverageProduct.INSURANCE);
        AttributionPolicy.Decision yes = AttributionPolicy.evaluate(NOW.plusSeconds(60), NOW, false, false,
                agreement(CoverageProduct.FINANCING, true, false));
        AttributionEvent contact = AttributionEvent.record(request, AttributionKind.CONTACT,
                RuleEvent.QUALIFIED_CONTACT, null, "USD", yes, new BigDecimal("10"), NOW);
        AttributionEvent closing = AttributionEvent.record(request, AttributionKind.CLOSING, RuleEvent.CLOSING,
                new BigDecimal("400"), "USD", yes, new BigDecimal("40"), NOW);
        AttributionEvent annulled = AttributionEvent.record(request, AttributionKind.CANCELLATION, RuleEvent.CLOSING,
                new BigDecimal("400"), "USD", yes, new BigDecimal("40"), NOW);
        AttributionEvent outside = AttributionEvent.record(request, AttributionKind.CLOSING, RuleEvent.CLOSING,
                new BigDecimal("400"), "USD", new AttributionPolicy.Decision(false, AttributionPolicy.Reason.OUTSIDE_WINDOW),
                new BigDecimal("40"), NOW);
        assertEquals(BigDecimal.ZERO.setScale(2), outside.getExpectedAmount());
        assertEquals("2026-12", closing.getPeriod());
        Reconciliation reconciliation = Reconciliation.open(request.getPartnerId(), "2026-12", "USD");
        reconciliation.compute(List.of(contact, closing, annulled, outside), NOW);
        assertEquals(new BigDecimal("10"), reconciliation.getExpectedTotal());
        assertEquals(1, reconciliation.getAcceptedRequests());
        assertEquals(2, reconciliation.getClosings());
        assertEquals(1, reconciliation.getCancellations());
        assertEquals(1, reconciliation.getNotAttributable());
        reconciliation.moveTo(ReconciliationStatus.SENT, null);
        contact.answer(LineStatus.CONFIRMED, null);
        closing.answer(LineStatus.DISPUTED, "No reconocemos la póliza");
        reconciliation.refreshConfirmed(List.of(contact, closing, annulled, outside));
        assertEquals(new BigDecimal("10"), reconciliation.getConfirmedTotal());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> reconciliation.compute(List.of(), NOW), "a sent reconciliation is not recomputed");
    }
}
