package ai.motoria.financing.domain;

import ai.motoria.financing.domain.LoanProduct.Issue;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoanProductTest {

    static LoanProduct product() {
        return LoanProduct.create(UUID.randomUUID(), new LoanTerms("Prendario", "CRC", new BigDecimal("9.95"),
                RateType.VARIABLE, new BigDecimal("20"), 12, 96, new BigDecimal("40"), new BigDecimal("1.5"),
                new BigDecimal("1000000"), new BigDecimal("40000000"), 15, 6, true, null));
    }

    private static final BigDecimal PRICE = new BigDecimal("10000000");

    @Test
    void aRequestWithinTheConditionsHasNoIssues() {
        assertTrue(product().issues(PRICE, new BigDecimal("2000000"), 72, 2020, 2026, 24).isEmpty());
    }

    @Test
    void minimumDownPaymentIsAPercentOfThePrice() {
        assertEquals(new BigDecimal("2000000.00"), product().minDownPayment(PRICE));
        assertEquals(List.of(Issue.DOWN_PAYMENT_TOO_LOW),
                product().issues(PRICE, new BigDecimal("1999999"), 72, 2020, 2026, 24));
        assertTrue(product().issues(PRICE, new BigDecimal("1999999.99"), 72, 2020, 2026, 24).isEmpty());
    }

    @Test
    void checksTermAmountAgeAndEmployment() {
        List<Issue> issues = product().issues(PRICE, new BigDecimal("9500000"), 120, 2005, 2026, 3);
        assertTrue(issues.contains(Issue.TERM_OUT_OF_RANGE));
        assertTrue(issues.contains(Issue.AMOUNT_TOO_LOW));
        assertTrue(issues.contains(Issue.VEHICLE_TOO_OLD));
        assertTrue(issues.contains(Issue.EMPLOYMENT_TOO_SHORT));
        assertTrue(product().issues(new BigDecimal("60000000"), new BigDecimal("12000000"), 72, null, 2026, null)
                .contains(Issue.AMOUNT_TOO_HIGH));
    }

    @Test
    void vehicleAgeIsCountedAtTheEndOfTheLoan() {
        // A 2016 car in 2026 is 10 years old; 60 months later it is 15: accepted. 72 months makes it 16.
        assertTrue(product().issues(PRICE, new BigDecimal("2000000"), 60, 2016, 2026, 24).isEmpty());
        assertEquals(List.of(Issue.VEHICLE_TOO_OLD),
                product().issues(PRICE, new BigDecimal("2000000"), 72, 2016, 2026, 24));
    }

    @Test
    void originationFeeIsAPercentOfTheLoan() {
        assertEquals(new BigDecimal("120000.00"), product().originationFee(new BigDecimal("8000000")));
    }

    @Test
    void applicationLifecycleOnlyLetsTheBankDecideOnce() {
        CreditApplication application = CreditApplication.send(new CreditApplication.Snapshot(UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "Toyota Corolla 2019", 2019, "CRC", PRICE,
                new BigDecimal("2000000"), 72, new BigDecimal("9.95"), new BigDecimal("150000"),
                new BigDecimal("1000000"), new BigDecimal("400000"), BigDecimal.ZERO, EmploymentType.SALARIED, 24,
                new BigDecimal("15"), CapacityResult.FITS, 2));
        assertEquals(new BigDecimal("8000000"), application.getLoanAmount());
        assertEquals(CreditApplicationStatus.SENT, application.getStatus());
        assertTrue(application.startReview());
        application.preapprove("Traiga la orden patronal", new CreditApplication.Offer(new BigDecimal("9.5"), 72, null),
                UUID.randomUUID(), java.time.Instant.now());
        assertEquals(CreditApplicationStatus.PREAPPROVED, application.getStatus());
        assertThrows(IllegalStateException.class,
                () -> application.decline("no", UUID.randomUUID(), java.time.Instant.now()));
        application.withdraw(java.time.Instant.now());
        assertEquals(CreditApplicationStatus.WITHDRAWN, application.getStatus());
        assertThrows(IllegalStateException.class, () -> application.withdraw(java.time.Instant.now()));
    }
}
