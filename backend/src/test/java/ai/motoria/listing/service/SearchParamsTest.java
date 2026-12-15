package ai.motoria.listing.service;

import ai.motoria.listing.dto.ListingSearchRequest;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SearchParamsTest {

    @Test
    void buildsTheSearchRequestFromTheSavedParameters() {
        ListingSearchRequest request = SearchParams.toRequest(Map.of("brand", List.of("Toyota", "Nissan"),
                "maxPrice", List.of("9000000")));
        assertEquals(List.of("Toyota", "Nissan"), request.brand);
        assertEquals("9000000", request.maxPrice);
        assertEquals("NEWEST", request.sort);
    }

    @Test
    void rejectsUnknownOrPagingParameters() {
        assertThrows(IllegalArgumentException.class, () -> SearchParams.toRequest(Map.of("sellerId", List.of("x"))));
        assertThrows(IllegalArgumentException.class, () -> SearchParams.toRequest(Map.of("page", List.of("2"))));
        assertThrows(IllegalArgumentException.class,
                () -> SearchParams.toRequest(Map.of("maxPrice", List.of("1", "2"))));
    }

    @Test
    void buildsTheLinkToTheSearchPage() {
        assertEquals("brand=Land+Rover",
                SearchParams.queryString(SearchParams.normalize(Map.of("brand", List.of("Land Rover", " ")))));
        assertEquals("/alerts", SavedSearchService.searchLink(Map.of("q", List.of("x".repeat(400)))));
    }
}
