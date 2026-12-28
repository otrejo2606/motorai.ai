package ai.motoria.vehiclereport.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Mileage the seller declared against the odometer printed on the card of the technical review (DEKRA, «TIVE») that the
 * seller handed over. The card is the only source: Motoria queries nobody. Every result is a datum to verify, never a
 * statement about the vehicle or its seller: a lower declared mileage may be a typing mistake or an outdated listing.
 * The card arrives already in kilometers (its reader converts miles).
 */
public final class ReviewMileageCheck {

    static final double DAYS_PER_YEAR = 365.25;

    public enum Status {
        /** There is no card, or its odometer could not be read. */
        NO_CARD,
        /** There is a card but no declared mileage to compare with. */
        NO_DECLARED,
        /** Declared at or above the card, by no more than what the vehicle could have run since the review. */
        CONSISTENT,
        /** Declared lower than the card beyond the tolerance. */
        DECLARED_BELOW_REVIEW,
        /** Declared much higher than the card for the time elapsed since the review: worth a second look. */
        UNUSUAL_INCREASE
    }

    /**
     * @param toleranceKm  slack for rounding and reading differences
     * @param maxKmPerYear most kilometers a vehicle is expected to run in a year (an ASSUMPTION to calibrate); 0 or
     *                     less turns the «unusual increase» notice off
     */
    public record Settings(int toleranceKm, int maxKmPerYear) {
    }

    /**
     * @param declaredKm     mileage declared in the listing; null when there is none
     * @param reviewKm       «odómetro actual» of the card, in kilometers
     * @param previousKm     «odómetro anterior» of the same card; null when the card does not print it
     * @param inspectionDate date of the review; null when it was not read
     * @param today          day of the evaluation
     */
    public record Input(Integer declaredKm, Integer reviewKm, Integer previousKm, LocalDate inspectionDate,
                        LocalDate today) {
    }

    /**
     * @param previousHigher  the card itself prints a current odometer lower than its previous one
     * @param differenceKm    declared minus card; null without both
     * @param allowedIncrease most kilometers above the card that are still coherent today; null when it is not
     *                        evaluated (no date or the rule is off)
     */
    public record Result(Status status, boolean previousHigher, Integer differenceKm, Long allowedIncrease) {

        /** Something a person should look at before trusting the mileage. */
        public boolean inconsistent() {
            return previousHigher || status == Status.DECLARED_BELOW_REVIEW;
        }
    }

    private ReviewMileageCheck() {
    }

    public static Result evaluate(Input input, Settings settings) {
        Integer review = input.reviewKm();
        if (review == null || review < 0) {
            return new Result(Status.NO_CARD, false, null, null);
        }
        // Same rule as the checks of the card (TivePolicy, ODOMETER_ORDER): both numbers come from the same document.
        boolean previousHigher = input.previousKm() != null && review < input.previousKm();
        Integer declared = input.declaredKm();
        if (declared == null || declared < 0) {
            return new Result(Status.NO_DECLARED, previousHigher, null, null);
        }
        int tolerance = Math.max(0, settings.toleranceKm());
        int difference = declared - review;
        if (difference < -tolerance) {
            return new Result(Status.DECLARED_BELOW_REVIEW, previousHigher, difference, null);
        }
        Long allowed = allowedIncrease(input.inspectionDate(), input.today(), tolerance, settings.maxKmPerYear());
        if (allowed != null && difference > allowed) {
            return new Result(Status.UNUSUAL_INCREASE, previousHigher, difference, allowed);
        }
        return new Result(Status.CONSISTENT, previousHigher, difference, allowed);
    }

    private static Long allowedIncrease(LocalDate inspectionDate, LocalDate today, int tolerance, int maxKmPerYear) {
        if (inspectionDate == null || today == null || maxKmPerYear <= 0) {
            return null;
        }
        long days = Math.max(0, ChronoUnit.DAYS.between(inspectionDate, today));
        return tolerance + Math.round(maxKmPerYear * (days / DAYS_PER_YEAR));
    }
}
