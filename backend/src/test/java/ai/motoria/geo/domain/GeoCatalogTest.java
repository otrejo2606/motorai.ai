package ai.motoria.geo.domain;

import ai.motoria.common.domain.GeoPoint;
import ai.motoria.common.port.GeoPlace;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-ubicacion-cercania: lugar más cercano (centroide o cabecera) y búsqueda por código. */
class GeoCatalogTest {

    static final GeoPlace SAN_JOSE = canton("101", "SAN_JOSE", "San José", 9.93333, -84.0833);
    static final GeoPlace ESCAZU = canton("102", "SAN_JOSE", "Escazú", 9.91667, -84.13333);
    static final GeoPlace CARTAGO = canton("301", "CARTAGO", "Cartago", 9.86429, -83.92071);
    static final GeoPlace SAN_RAFAEL_ESCAZU = new GeoPlace("SAN_JOSE", "102", "Escazú", "10202", "San Rafael", 9.93, -84.14);

    private final GeoCatalog catalog = new GeoCatalog(List.of(CARTAGO, ESCAZU, SAN_JOSE), List.of(SAN_RAFAEL_ESCAZU));

    @Test
    void nearestShouldBeThePlaceWithTheClosestReferencePoint() {
        // Junto a la cabecera de Cartago.
        assertEquals("301", catalog.nearest(new GeoPoint(9.86, -83.92)).orElseThrow().code());
        // En el centro de San José.
        assertEquals("101", catalog.nearest(new GeoPoint(9.935, -84.08)).orElseThrow().code());
        // Más cerca del punto del distrito San Rafael que del de Escazú: gana el distrito, con su cantón.
        GeoPlace district = catalog.nearest(new GeoPoint(9.931, -84.141)).orElseThrow();
        assertEquals("10202", district.code());
        assertEquals("102", district.cantonCode());
        assertEquals("Escazú", district.cantonName());
        // Lejos de todo (Liberia): el más cercano igual, nunca vacío.
        assertEquals("102", catalog.nearest(new GeoPoint(10.63, -85.44)).orElseThrow().cantonCode());
    }

    @Test
    void nearestOnAnEmptyCatalogShouldBeEmpty() {
        assertTrue(new GeoCatalog(List.of(), List.of()).nearest(new GeoPoint(9.9, -84.1)).isEmpty());
    }

    @Test
    void findShouldOnlyAcceptADistrictOfItsCanton() {
        assertEquals("102", catalog.find("102", null).orElseThrow().code());
        assertEquals("10202", catalog.find("102", "10202").orElseThrow().code());
        assertTrue(catalog.find("101", "10202").isEmpty());
        assertTrue(catalog.find("10202", null).isEmpty());
        assertTrue(catalog.find("999", null).isEmpty());
        assertEquals("10202", catalog.find("10202").orElseThrow().code());
        assertEquals(List.of("101", "102", "301"), catalog.cantons().stream().map(GeoPlace::code).toList());
    }

    static GeoPlace canton(String code, String province, String name, double latitude, double longitude) {
        return new GeoPlace(province, code, name, null, null, latitude, longitude);
    }
}
