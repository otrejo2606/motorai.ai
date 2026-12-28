package ai.motoria.common.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-ubicacion-cercania: haversine, caja de límites y redondeo a ~1 km. */
class GeoPointTest {

    @Test
    void haversineShouldMatchKnownDistances() {
        // Un grado de latitud: pi * R / 180 = 111.195 km.
        assertEquals(111.195, new GeoPoint(9, -84).distanceKm(new GeoPoint(10, -84)), 0.001);
        // Un cuarto del ecuador.
        assertEquals(Math.PI * GeoPoint.EARTH_RADIUS_KM / 2, new GeoPoint(0, 0).distanceKm(new GeoPoint(0, 90)), 1e-6);
        // Simetrica y cero en el mismo punto.
        GeoPoint sanJose = new GeoPoint(9.93333, -84.0833);
        GeoPoint cartago = new GeoPoint(9.86429, -83.92071);
        assertEquals(sanJose.distanceKm(cartago), cartago.distanceKm(sanJose), 1e-9);
        assertEquals(0, sanJose.distanceKm(sanJose), 1e-9);
        // San José - Cartago: unos 19 km en línea recta.
        assertEquals(19.4, sanJose.distanceKm(cartago), 0.5);
    }

    @Test
    void boundingBoxShouldContainEveryPointOfTheCircle() {
        GeoPoint center = new GeoPoint(9.93, -84.08);
        for (int radius : new int[] {10, 25, 50, 100}) {
            GeoPoint.BoundingBox box = center.boundingBox(radius);
            for (int degrees = 0; degrees < 360; degrees += 5) {
                GeoPoint edge = destination(center, radius * 0.999, degrees);
                assertTrue(box.contains(edge), "radius " + radius + " bearing " + degrees);
                assertTrue(center.distanceKm(edge) <= radius);
            }
            // Fuera del circulo y de la caja.
            assertFalse(box.contains(destination(center, radius * 1.6, 0)));
        }
    }

    @Test
    void coarseShouldRoundToTwoDecimals() {
        GeoPoint coarse = new GeoPoint(9.918765, -84.136543).coarse();
        assertEquals(9.92, coarse.latitude());
        assertEquals(-84.14, coarse.longitude());
        // El redondeo mueve el punto a lo sumo ~0.8 km.
        assertTrue(new GeoPoint(9.918765, -84.136543).distanceKm(coarse) < 0.8);
    }

    @Test
    void invalidCoordinatesShouldBeRejected() {
        assertThrows(IllegalArgumentException.class, () -> new GeoPoint(91, 0));
        assertThrows(IllegalArgumentException.class, () -> new GeoPoint(0, -181));
        assertThrows(IllegalArgumentException.class, () -> new GeoPoint(Double.NaN, 0));
    }

    /** Punto a una distancia y rumbo dados (fórmula directa sobre la esfera). */
    private static GeoPoint destination(GeoPoint start, double km, double bearingDegrees) {
        double delta = km / GeoPoint.EARTH_RADIUS_KM;
        double theta = Math.toRadians(bearingDegrees);
        double phi1 = Math.toRadians(start.latitude());
        double lambda1 = Math.toRadians(start.longitude());
        double phi2 = Math.asin(Math.sin(phi1) * Math.cos(delta) + Math.cos(phi1) * Math.sin(delta) * Math.cos(theta));
        double lambda2 = lambda1 + Math.atan2(Math.sin(theta) * Math.sin(delta) * Math.cos(phi1),
                Math.cos(delta) - Math.sin(phi1) * Math.sin(phi2));
        return new GeoPoint(Math.toDegrees(phi2), Math.toDegrees(lambda2));
    }
}
