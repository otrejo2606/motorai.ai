package ai.motoria.listing.domain;

/**
 * Order of the public search. NEWEST, YEAR_ASC and MILEAGE_ASC were added by add-busqueda-dinamica; price orders compare
 * the amount as stored, in the currency of each listing (design D5).
 */
public enum ListingSort {
    RELEVANCE,
    NEWEST,
    PRICE_ASC,
    PRICE_DESC,
    YEAR_DESC,
    YEAR_ASC,
    MILEAGE_ASC
}
