package ai.motoria.listing.domain;

import java.util.List;

/**
 * Makes of the «Premium» shortcut (add-atajos-agencia-premium): luxury and high-end makes, as catalog make codes.
 * A listing whose make is not in the catalog matches by the slug of its brand (ListingSearchSql.MAKE_KEY).
 */
public final class ListingSegments {

    public static final List<String> PREMIUM_MAKES = List.of(
            "ACURA", "ALFA-ROMEO", "ASTON-MARTIN", "AUDI", "BENTLEY", "BMW", "CADILLAC", "FERRARI", "GENESIS",
            "INFINITI", "JAGUAR", "LAMBORGHINI", "LAND-ROVER", "LEXUS", "LINCOLN", "MASERATI", "MCLAREN",
            "MERCEDES-BENZ", "PORSCHE", "ROLLS-ROYCE", "TESLA", "VOLVO");

    private ListingSegments() {
    }
}
