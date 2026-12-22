package ai.motoria.common.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A point on Earth in decimal degrees (WGS84), used by add-ubicacion-cercania. It never holds the exact position of a
 * person: the buyer's point is {@link #coarse() rounded to about 1 km} before it reaches the API, and a listing only
 * stores the approximate centroid of its canton or district.
 */
public record GeoPoint(double latitude, double longitude) {

    /** Mean Earth radius (IUGG), in kilometres. */
    public static final double EARTH_RADIUS_KM = 6371.0088;

    /** Decimals kept by {@link #coarse()}: 0.01 degrees is about 1.1 km of latitude. */
    public static final int COARSE_DECIMALS = 2;

    public GeoPoint {
        if (!valid(latitude, longitude)) {
            throw new IllegalArgumentException("Invalid coordinates");
        }
    }

    public static boolean valid(double latitude, double longitude) {
        return Double.isFinite(latitude) && Double.isFinite(longitude)
                && latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180;
    }

    /** The same point rounded to {@link #COARSE_DECIMALS} decimals (about 1 km). */
    public GeoPoint coarse() {
        return new GeoPoint(round(latitude, COARSE_DECIMALS), round(longitude, COARSE_DECIMALS));
    }

    /** Great-circle distance in kilometres (haversine formula). */
    public double distanceKm(GeoPoint other) {
        double phi1 = Math.toRadians(latitude);
        double phi2 = Math.toRadians(other.latitude);
        double deltaPhi = Math.toRadians(other.latitude - latitude);
        double deltaLambda = Math.toRadians(other.longitude - longitude);
        double a = Math.sin(deltaPhi / 2) * Math.sin(deltaPhi / 2)
                + Math.cos(phi1) * Math.cos(phi2) * Math.sin(deltaLambda / 2) * Math.sin(deltaLambda / 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    /**
     * Latitude and longitude limits that contain every point within {@code radiusKm}: a cheap pre-filter (served by a
     * plain B-tree index) before the exact haversine distance. Slightly larger than the circle, never smaller.
     */
    public BoundingBox boundingBox(double radiusKm) {
        double deltaLatitude = Math.toDegrees(radiusKm / EARTH_RADIUS_KM);
        double cosine = Math.cos(Math.toRadians(latitude));
        double deltaLongitude = cosine < 1e-6 ? 180 : Math.min(180, deltaLatitude / cosine);
        return new BoundingBox(Math.max(-90, latitude - deltaLatitude), Math.min(90, latitude + deltaLatitude),
                Math.max(-180, longitude - deltaLongitude), Math.min(180, longitude + deltaLongitude));
    }

    /** Inclusive latitude and longitude limits (no wrap around the antimeridian: Costa Rica is far from it). */
    public record BoundingBox(double minLatitude, double maxLatitude, double minLongitude, double maxLongitude) {

        public boolean contains(GeoPoint point) {
            return point.latitude() >= minLatitude && point.latitude() <= maxLatitude
                    && point.longitude() >= minLongitude && point.longitude() <= maxLongitude;
        }
    }

    static double round(double value, int decimals) {
        return BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).doubleValue();
    }
}
