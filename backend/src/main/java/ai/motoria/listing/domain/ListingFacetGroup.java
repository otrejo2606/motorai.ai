package ai.motoria.listing.domain;

/**
 * Groups of filters of the public search (add-busqueda-dinamica, design D2). The count of a facet is computed with
 * every filter except the ones of its own group, so a multi-select keeps showing the other options of the group.
 * BRAND covers brands and models (the model facet lists the models of the chosen brands).
 */
public enum ListingFacetGroup {
    BRAND,
    MODEL,
    /** Catalog version codes (add-catalogo-vehiculos); catalog makes and models belong to BRAND and MODEL. */
    VERSION,
    PROVINCE,
    FUEL,
    TRANSMISSION,
    DRIVETRAIN,
    BODY_TYPE,
    USAGE,
    CARGO_BODY_TYPE,
    EXTERIOR_COLOR,
    CONDITION,
    PLATE_DIGIT,
    FEATURE,
    PRICE,
    YEAR,
    MILEAGE,
    DISPLACEMENT,
    SEATS,
    CARGO_CAPACITY,
    TAX_PAID,
    INSPECTION_CURRENT,
    SINGLE_OWNER,
    ACCEPTS_TRADE_IN,
    NEGOTIABLE,
    CERTIFIED,
    /** Listings that include the transfer with the allied notary (add-citas-y-compraventa). */
    NOTARIAL_TRANSFER,
    TRUST_LEVEL,
    /** Minimum level of a valid inspection certificate (add-inspeccion-ia-certificacion). */
    CERTIFICATION,
    TEXT
}
