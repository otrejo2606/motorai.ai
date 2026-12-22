package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Implemented by {@code listing} for the price guide (add-bluebook): the listings as ANONYMOUS observations. Nothing
 * here identifies a listing, a vehicle, a plate nor a seller. Listings with «Precio a consultar» never take part (their
 * price is not public) and neither do new vehicles (the guide is about used ones).
 */
public interface ListingBluebookPort {

    /**
     * Published used listings with a positive price.
     *
     * @param makeKey  catalog make code in upper case (TOYOTA) or the slug of the brand; null for every make
     * @param modelKey catalog model code in upper case (TOYOTA.HILUX) or make and slug of the model; null for every one
     */
    List<Observation> published(String countryCode, String makeKey, String modelKey);

    /** Used listings sold in {@code [from, to)}, with the last price the listing had and the days it was published. */
    List<Sale> soldBetween(String countryCode, Instant from, Instant to);

    /**
     * Keeps the price trajectory of every listing ({@code listing.listing_price_history}): one row for each published,
     * paused or sold listing whose price, currency or status differs from its last row. Idempotent for a day.
     *
     * @return rows written
     */
    int recordPriceTrajectory(String countryCode, LocalDate day);

    /**
     * @param brand as sellers wrote it
     * @param model as sellers wrote it
     */
    record Observation(String makeKey, String modelKey, String brand, String model, Integer modelYear, String category,
                       BigDecimal price, String currency, Integer mileage) {
    }

    /**
     * @param daysListed days between publication and sale; null when unknown
     */
    record Sale(String makeKey, String modelKey, String brand, String model, Integer modelYear, String category,
                BigDecimal price, String currency, Integer daysListed) {
    }
}
