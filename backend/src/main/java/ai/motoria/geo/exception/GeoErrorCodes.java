package ai.motoria.geo.exception;

/** Stable error codes of the geo module (add-ubicacion-cercania); the portal translates them. */
public final class GeoErrorCodes {

    /** The canton or district code does not exist (or the district is not of that canton). HTTP 400. */
    public static final String GEO_PLACE_UNKNOWN = "GEO_PLACE_UNKNOWN";
    /** Latitude or longitude out of range. HTTP 400. */
    public static final String GEO_COORDINATES_INVALID = "GEO_COORDINATES_INVALID";

    private GeoErrorCodes() {
    }
}
