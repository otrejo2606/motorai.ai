package ai.motoria.listing.service;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.listing.domain.ListingFilter;
import ai.motoria.listing.domain.SearchOrigin;
import ai.motoria.listing.dto.ListingSearchRequest;
import ai.motoria.listing.exception.ListingErrorCodes;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** add-ubicacion-cercania: el punto del comprador y el radio en la consulta de la búsqueda. */
class ListingSearchOriginParserTest {

    private static ListingFilter parse(String lat, String lng, String radius) {
        ListingSearchRequest request = new ListingSearchRequest();
        request.nearLat = lat;
        request.nearLng = lng;
        request.radiusKm = radius;
        return ListingSearchParser.parse(request, "CRC");
    }

    @Test
    void pointShouldBeRoundedToAboutOneKilometre() {
        SearchOrigin origin = parse("9.918765", "-84.136543", "50").origin();
        assertEquals(9.92, origin.point().latitude());
        assertEquals(-84.14, origin.point().longitude());
        assertEquals(50, origin.radiusKm());
        // Dos puntos dentro del mismo ~1 km dan el mismo filtro (misma clave de la cache de facetas).
        assertEquals(parse("9.9212", "-84.1449", "50"), parse("9.918765", "-84.136543", "50"));
    }

    @Test
    void withoutPointThereIsNoOriginAndTheRadiusIsIgnored() {
        assertNull(parse(null, null, null).origin());
        assertNull(parse(" ", "", "25").origin());
        assertNull(parse("9.9", "-84.1", null).origin().radiusKm());
    }

    @Test
    void invalidValuesShouldGiveTheStableCode() {
        for (String[] values : List.of(
                new String[] {"9.9", null, null},
                new String[] {null, "-84.1", null},
                new String[] {"91", "-84.1", null},
                new String[] {"9.9", "-181", null},
                new String[] {"NaN", "-84.1", null},
                new String[] {"abc", "-84.1", null},
                new String[] {"9.9", "-84.1", "30"},
                new String[] {"9.9", "-84.1", "-10"},
                new String[] {"9.9", "-84.1", "ten"})) {
            InvalidRequestException error = assertThrows(InvalidRequestException.class,
                    () -> parse(values[0], values[1], values[2]), String.join(",", String.valueOf(values[0]),
                            String.valueOf(values[1]), String.valueOf(values[2])));
            assertEquals(ListingErrorCodes.LISTING_SEARCH_VALUE_INVALID, error.getCode());
        }
    }

    @Test
    void savedSearchesShouldKeepTheNearbyParameters() {
        Map<String, List<String>> params = Map.of("nearLat", List.of("9.93"), "nearLng", List.of("-84.08"),
                "radiusKm", List.of("25"));
        ListingFilter filter = ListingSearchParser.parse(SearchParams.toRequest(params), "CRC");
        assertEquals(25, filter.origin().radiusKm());
        assertEquals(List.of("nearLat", "nearLng", "radiusKm"), List.copyOf(SearchParams.normalize(params).keySet()));
    }
}
