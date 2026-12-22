package ai.motoria.geo.domain;

import ai.motoria.common.domain.GeoPoint;
import ai.motoria.common.port.GeoPlace;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Cantons and districts of Costa Rica with their approximate reference points (add-ubicacion-cercania). Immutable and
 * pure: the service loads it once from the {@code geo} tables. A district is only listed when its reference point is
 * known, so a canton may have no districts; {@link #nearest} then answers with the canton.
 */
public final class GeoCatalog {

    private final List<GeoPlace> cantons;
    private final List<GeoPlace> districts;
    private final Map<String, GeoPlace> byCode = new HashMap<>();

    public GeoCatalog(List<GeoPlace> cantons, List<GeoPlace> districts) {
        Comparator<GeoPlace> order = Comparator.comparing(GeoPlace::code);
        this.cantons = cantons.stream().sorted(order).toList();
        this.districts = districts.stream().sorted(order).toList();
        this.cantons.forEach(canton -> byCode.put(canton.code(), canton));
        this.districts.forEach(district -> byCode.put(district.code(), district));
    }

    public List<GeoPlace> cantons() {
        return cantons;
    }

    public List<GeoPlace> districts() {
        return districts;
    }

    public Optional<GeoPlace> find(String code) {
        return code == null ? Optional.empty() : Optional.ofNullable(byCode.get(code.trim()));
    }

    /** The canton, or its district when {@code districtCode} is given: a district of another canton is not found. */
    public Optional<GeoPlace> find(String cantonCode, String districtCode) {
        Optional<GeoPlace> canton = find(cantonCode).filter(place -> !place.isDistrict());
        if (canton.isEmpty() || districtCode == null || districtCode.isBlank()) {
            return canton;
        }
        return find(districtCode).filter(place -> place.isDistrict() && place.cantonCode().equals(cantonCode.trim()));
    }

    /**
     * The place whose reference point is nearest (haversine) among every district and every canton: a district wins
     * when its point is the nearest one, otherwise the canton. Ties go to the lowest code, so the answer is stable.
     */
    public Optional<GeoPlace> nearest(GeoPoint point) {
        GeoPlace best = null;
        double bestDistance = Double.MAX_VALUE;
        for (List<GeoPlace> places : List.of(districts, cantons)) {
            for (GeoPlace place : places) {
                double distance = point.distanceKm(place.point());
                if (distance < bestDistance) {
                    best = place;
                    bestDistance = distance;
                }
            }
        }
        return Optional.ofNullable(best);
    }
}
