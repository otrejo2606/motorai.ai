package ai.motoria.common.port;

import ai.motoria.common.domain.GeoPoint;

import java.util.Optional;

/**
 * Implemented by {@code geo} (add-ubicacion-cercania). Other modules never read the {@code geo} schema: a listing asks
 * this port for the canton or district the seller chose, and the search for the reference point of the buyer's place.
 */
public interface GeoPlacePort {

    /**
     * The place of this code: a canton code ({@code 102}) or a district code ({@code 10201}). Empty when unknown.
     */
    Optional<GeoPlace> find(String code);

    /** The canton, or the district of that canton when {@code districtCode} is given and belongs to it. */
    Optional<GeoPlace> find(String cantonCode, String districtCode);

    /** The place whose reference point is nearest to {@code point} (districts when known, else cantons). */
    Optional<GeoPlace> nearest(GeoPoint point);

    /**
     * The canton of {@code province} whose name matches {@code name} ignoring case and accents («San José» = «san
     * jose»), for inputs that carry names instead of codes (dealer CSV). Empty when unknown or ambiguous.
     */
    default Optional<GeoPlace> cantonByName(String province, String name) {
        return Optional.empty();
    }
}
