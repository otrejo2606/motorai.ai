package ai.motoria.common.port;

/**
 * A canton or district of Costa Rica (add-ubicacion-cercania) with the approximate coordinates of its reference
 * point (see {@code backend/src/main/resources/geo/ATTRIBUTION.md}). {@code districtCode} and {@code districtName}
 * are null for a canton. {@code province} is the name of the {@code Province} enum (SAN_JOSE...).
 */
public record GeoPlace(
        String province,
        String cantonCode,
        String cantonName,
        String districtCode,
        String districtName,
        double latitude,
        double longitude) {

    public boolean isDistrict() {
        return districtCode != null;
    }

    /** The most precise code: the district's when it is one, else the canton's. */
    public String code() {
        return districtCode != null ? districtCode : cantonCode;
    }

    public ai.motoria.common.domain.GeoPoint point() {
        return new ai.motoria.common.domain.GeoPoint(latitude, longitude);
    }
}
