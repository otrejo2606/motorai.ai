package ai.motoria.listing.domain;

/**
 * Order of the public search. NEWEST, YEAR_ASC and MILEAGE_ASC were added by add-busqueda-dinamica; price orders compare
 * the price in colones of every listing (audit finding 5, V122), whatever the currency it was published in.
 */
public enum ListingSort {
    RELEVANCE,
    NEWEST,
    PRICE_ASC,
    PRICE_DESC,
    YEAR_DESC,
    YEAR_ASC,
    MILEAGE_ASC,
    /**
     * «Más cercanos» (add-ubicacion-cercania): by approximate distance to the buyer's point, listings without a place
     * last. Without a buyer point it behaves as RELEVANCE.
     */
    DISTANCE
}
