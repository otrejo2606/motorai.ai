package ai.motoria.vehiclereport.domain;

import ai.motoria.vehiclereport.domain.ReviewMileageCheck.Input;
import ai.motoria.vehiclereport.domain.ReviewMileageCheck.Result;
import ai.motoria.vehiclereport.domain.ReviewMileageCheck.Settings;
import ai.motoria.vehiclereport.domain.ReviewMileageCheck.Status;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * add-informe-vehiculo: the mileage the seller declared against the odometer of the card of the technical review
 * (DEKRA) the seller handed over. Synthetic numbers only.
 */
class ReviewMileageCheckTest {

    private static final Settings RULES = new Settings(1000, 40000);
    private static final LocalDate INSPECTED = LocalDate.of(2026, 6, 22);
    /** Half a year later (183 days): the vehicle could have run 20 041 km more, plus the tolerance. */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 22);
    private static final long ALLOWED = 1000 + Math.round(40000 * (183 / 365.25));

    private static Result check(Integer declared, Integer review, Integer previous) {
        return ReviewMileageCheck.evaluate(new Input(declared, review, previous, INSPECTED, TODAY), RULES);
    }

    @Test
    void aDeclaredMileageBelowTheCardBeyondTheToleranceIsAnInconsistency() {
        Result result = check(80000, 120000, null);
        assertEquals(Status.DECLARED_BELOW_REVIEW, result.status());
        assertEquals(-40000, result.differenceKm());
        assertTrue(result.inconsistent());
    }

    @Test
    void theToleranceIsInclusiveBelowTheCard() {
        assertEquals(Status.CONSISTENT, check(119000, 120000, null).status());
        assertEquals(Status.DECLARED_BELOW_REVIEW, check(118999, 120000, null).status());
        assertEquals(Status.CONSISTENT, check(120000, 120000, null).status());
    }

    @Test
    void aDeclaredMileageAboveTheCardWithinWhatTheVehicleCouldRunIsConsistent() {
        Result result = check(128000, 120000, 105000);
        assertEquals(Status.CONSISTENT, result.status());
        assertEquals(8000, result.differenceKm());
        assertEquals(ALLOWED, result.allowedIncrease());
        assertFalse(result.inconsistent());
    }

    @Test
    void anIncreaseTooHighForTheTimeElapsedIsASoftNoticeNotAnInconsistency() {
        assertEquals(21041, ALLOWED);
        assertEquals(Status.CONSISTENT, check(120000 + (int) ALLOWED, 120000, null).status());
        Result result = check(120000 + (int) ALLOWED + 1, 120000, null);
        assertEquals(Status.UNUSUAL_INCREASE, result.status());
        assertFalse(result.inconsistent());
    }

    @Test
    void theAllowedIncreaseGrowsWithTheTimeSinceTheReview() {
        Input sameDay = new Input(125000, 120000, null, TODAY, TODAY);
        assertEquals(Status.UNUSUAL_INCREASE, ReviewMileageCheck.evaluate(sameDay, RULES).status());
        Input twoYears = new Input(195000, 120000, null, TODAY.minusYears(2), TODAY);
        assertEquals(Status.CONSISTENT, ReviewMileageCheck.evaluate(twoYears, RULES).status());
        // A review dated after today (a reading mistake) counts as no time elapsed, never as negative time.
        Input future = new Input(120500, 120000, null, TODAY.plusDays(40), TODAY);
        assertEquals(Status.CONSISTENT, ReviewMileageCheck.evaluate(future, RULES).status());
    }

    @Test
    void withoutADateOrWithTheRuleOffTheIncreaseIsNotJudged() {
        Result noDate = ReviewMileageCheck.evaluate(new Input(400000, 120000, null, null, TODAY), RULES);
        assertEquals(Status.CONSISTENT, noDate.status());
        assertNull(noDate.allowedIncrease());
        Result off = ReviewMileageCheck.evaluate(new Input(400000, 120000, null, INSPECTED, TODAY),
                new Settings(1000, 0));
        assertEquals(Status.CONSISTENT, off.status());
    }

    @Test
    void aCurrentOdometerBelowThePreviousOneOfTheSameCardIsAnInconsistency() {
        Result result = check(120500, 120000, 131000);
        assertEquals(Status.CONSISTENT, result.status());
        assertTrue(result.previousHigher());
        assertTrue(result.inconsistent());
        assertFalse(check(120500, 120000, 120000).previousHigher());
        // Also without a declared mileage to compare with.
        Result noDeclared = check(null, 120000, 131000);
        assertEquals(Status.NO_DECLARED, noDeclared.status());
        assertTrue(noDeclared.previousHigher());
    }

    @Test
    void withoutACardThereIsNothingToCompare() {
        Result result = check(80000, null, 70000);
        assertEquals(Status.NO_CARD, result.status());
        assertFalse(result.inconsistent());
        assertNull(result.differenceKm());
    }

    @Test
    void aNegativeToleranceCountsAsZero() {
        Result result = ReviewMileageCheck.evaluate(new Input(119999, 120000, null, INSPECTED, TODAY),
                new Settings(-5, 40000));
        assertEquals(Status.DECLARED_BELOW_REVIEW, result.status());
    }
}
