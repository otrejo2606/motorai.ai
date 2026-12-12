package ai.motoria.catalog.rest;

/**
 * Shape of the catalog codes received in a path or query (OWASP A03/A04): upper case letters, digits and hyphens per
 * part, parts separated by dots, the same rule as {@code VehicleCatalogCodes} and {@code ListingSearchParser}. A
 * malformed value is rejected with 400 before it reaches a query or becomes a cache key.
 */
final class CatalogCodeParam {

    static final String CODE = "[A-Z0-9]+(-[A-Z0-9]+)*([.][A-Z0-9]+(-[A-Z0-9]+)*)*";
    static final String MAKE = "[A-Z0-9]+(-[A-Z0-9]+)*";
    /** A VIN or its first characters (the WMI); spaces and hyphens are removed by the service. */
    static final String VIN = "[A-Za-z0-9 -]{3,20}";
    static final String VEHICLE_TYPE = "[A-Za-z]{1,12}";

    private CatalogCodeParam() {
    }
}
