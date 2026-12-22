package ai.motoria.listing.repository;

import ai.motoria.listing.domain.ListingFacetGroup;
import ai.motoria.listing.domain.ListingFilter;
import ai.motoria.listing.domain.ListingSort;
import ai.motoria.listing.dto.ListingSearchRequest;
import ai.motoria.listing.service.ListingSearchParser;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * add-ubicacion-cercania: «Más cercanos» y «A menos de N km» con haversine en SQL y caja de límites previa (sin PostGIS);
 * el punto del comprador solo viaja como parámetro y redondeado a ~1 km.
 */
class ListingSearchNearbySqlTest {

    private static ListingFilter filter(String lat, String lng, String radius) {
        ListingSearchRequest request = new ListingSearchRequest();
        request.nearLat = lat;
        request.nearLng = lng;
        request.radiusKm = radius;
        return ListingSearchParser.parse(request, "CRC");
    }

    @Test
    void distanceOrderShouldSortByHaversineWithListingsWithoutPlaceLast() {
        ListingSearchSql.Statement statement = ListingSearchSql.searchIds(filter("9.9187", "-84.1365", null),
                ListingSort.DISTANCE);

        assertTrue(statement.sql().contains(" ORDER BY (2 * 6371.0088 * asin(least(1, sqrt("), statement.sql());
        assertTrue(statement.sql().endsWith(" ASC NULLS LAST, l.id"));
        assertTrue(statement.sql().contains("radians(l.approx_latitude - :originLat)"));
        assertTrue(statement.sql().contains("radians(l.approx_longitude - :originLng)"));
        // Redondeado a 2 decimales; sin radio no hay condición de distancia.
        assertEquals(9.92, statement.parameters().get("originLat"));
        assertEquals(-84.14, statement.parameters().get("originLng"));
        assertFalse(statement.sql().contains(":originRadiusKm"));
        assertFalse(statement.sql().contains("9.9187"));
    }

    @Test
    void radiusShouldUseTheBoundingBoxBeforeTheExactDistance() {
        ListingFilter filter = filter("9.93", "-84.08", "25");
        ListingSearchSql.Statement count = ListingSearchSql.count(filter);
        String sql = count.sql();

        int box = sql.indexOf("l.approx_latitude BETWEEN :originMinLat AND :originMaxLat");
        int lng = sql.indexOf("l.approx_longitude BETWEEN :originMinLng AND :originMaxLng");
        int exact = sql.indexOf(" <= :originRadiusKm");
        assertTrue(box > 0 && lng > box && exact > lng, sql);
        assertEquals(25.0, count.parameters().get("originRadiusKm"));
        double minLat = (double) count.parameters().get("originMinLat");
        double maxLat = (double) count.parameters().get("originMaxLat");
        // 25 km son unos 0.225 grados de latitud a cada lado.
        assertEquals(9.93 - 0.2248, minLat, 0.001);
        assertEquals(9.93 + 0.2248, maxLat, 0.001);
        double minLng = (double) count.parameters().get("originMinLng");
        assertTrue(-84.08 - minLng > 0.2248, "the longitude span widens with the latitude");
    }

    @Test
    void radiusShouldApplyToEveryFacetAndTheSearch() {
        ListingFilter filter = filter("9.93", "-84.08", "10");
        for (ListingSearchSql.Statement statement : new ListingSearchSql.Statement[] {
                ListingSearchSql.searchIds(filter, ListingSort.NEWEST),
                ListingSearchSql.brandFacet(filter),
                ListingSearchSql.catalogFacet(ListingFacetGroup.PROVINCE, filter),
                ListingSearchSql.priceStats(filter),
                ListingSearchSql.flagFacets(filter)}) {
            assertTrue(statement.sql().contains(" <= :originRadiusKm"), statement.sql());
            assertEquals(10.0, statement.parameters().get("originRadiusKm"));
        }
        // Una faceta no se excluye por la distancia: no es un grupo.
        assertTrue(ListingSearchSql.where(filter, Set.of(ListingFacetGroup.PROVINCE)).sql().contains(":originRadiusKm"));
    }

    @Test
    void withoutBuyerPointEverythingShouldStayAsBefore() {
        ListingFilter none = filter(null, null, "25");
        assertNull(none.origin());
        ListingSearchSql.Statement statement = ListingSearchSql.searchIds(none, ListingSort.DISTANCE);
        // DISTANCE sin punto es la relevancia de siempre.
        assertEquals(ListingSearchSql.searchIds(ListingFilter.none(), ListingSort.RELEVANCE).sql(), statement.sql());
        assertFalse(statement.sql().contains("origin"));
    }
}
