package ai.motoria.inspection.domain;

/**
 * Location of a capture against the partner (F2 design D6): Haversine distance, outside when it exceeds the partner
 * radius plus the reported accuracy (at most {@value #MAX_ACCURACY_SLACK_METERS} m of slack). A missing location
 * keeps the photo but removes the partner seal.
 */
public final class CaptureLocationPolicy {

    static final int MAX_ACCURACY_SLACK_METERS = 100;
    private static final double EARTH_RADIUS_METERS = 6_371_000.0;

    private CaptureLocationPolicy() {
    }

    /**
     * @param distanceMeters null when the location is missing
     */
    public record Result(
            Integer distanceMeters,
            boolean outside,
            boolean missing) {
    }

    public static Result evaluate(Double latitude, Double longitude, Integer accuracyMeters, double partnerLatitude,
                                  double partnerLongitude, int radiusMeters) {
        if (latitude == null || longitude == null) {
            return new Result(null, false, true);
        }
        double distance = distanceMeters(latitude, longitude, partnerLatitude, partnerLongitude);
        int slack = accuracyMeters == null ? 0 : Math.max(0, Math.min(accuracyMeters, MAX_ACCURACY_SLACK_METERS));
        return new Result((int) Math.round(distance), distance > radiusMeters + slack, false);
    }

    public static double distanceMeters(double latitude1, double longitude1, double latitude2, double longitude2) {
        double phi1 = Math.toRadians(latitude1);
        double phi2 = Math.toRadians(latitude2);
        double deltaPhi = Math.toRadians(latitude2 - latitude1);
        double deltaLambda = Math.toRadians(longitude2 - longitude1);
        double a = Math.sin(deltaPhi / 2) * Math.sin(deltaPhi / 2)
                + Math.cos(phi1) * Math.cos(phi2) * Math.sin(deltaLambda / 2) * Math.sin(deltaLambda / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_METERS * c;
    }
}
