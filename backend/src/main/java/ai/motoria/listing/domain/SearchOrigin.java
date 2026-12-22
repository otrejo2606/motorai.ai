package ai.motoria.listing.domain;

import ai.motoria.common.domain.GeoPoint;

import java.util.List;
import java.util.Objects;

/**
 * The buyer's point for «Más cercanos» and «A menos de N km» (add-ubicacion-cercania). The point is always
 * {@link GeoPoint#coarse() rounded to about 1 km} (the portal sends the reference point of the buyer's canton or
 * district); {@code radiusKm} is null when only the order uses it. Part of the {@link ListingFilter}, so it is also a
 * key of the facet cache: the rounding keeps that key space small.
 */
public record SearchOrigin(GeoPoint point, Integer radiusKm) {

    /** Radii offered by the portal. */
    public static final List<Integer> RADII_KM = List.of(10, 25, 50, 100);

    public SearchOrigin {
        point = Objects.requireNonNull(point).coarse();
        if (radiusKm != null && !RADII_KM.contains(radiusKm)) {
            throw new IllegalArgumentException("Unsupported radius");
        }
    }

    public boolean hasRadius() {
        return radiusKm != null;
    }
}
