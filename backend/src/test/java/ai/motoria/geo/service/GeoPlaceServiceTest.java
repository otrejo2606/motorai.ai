package ai.motoria.geo.service;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.GeoPlace;
import ai.motoria.geo.dto.GeoViews;
import ai.motoria.geo.exception.GeoErrorCodes;
import ai.motoria.geo.repository.GeoPlaceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.lenient;

/** add-ubicacion-cercania: el cantón más cercano a un punto del navegador y la tabla en memoria. */
@ExtendWith(MockitoExtension.class)
class GeoPlaceServiceTest {

    static final GeoPlace ESCAZU = new GeoPlace("SAN_JOSE", "102", "Escazú", null, null, 9.91667, -84.13333);
    static final GeoPlace SANTA_ANA = new GeoPlace("SAN_JOSE", "109", "Santa Ana", null, null, 9.93333, -84.18333);
    static final GeoPlace SAN_RAFAEL = new GeoPlace("SAN_JOSE", "102", "Escazú", "10202", "San Rafael", 9.93, -84.14);

    @Mock
    GeoPlaceRepository repository;

    @InjectMocks
    GeoPlaceService service;

    @BeforeEach
    void setUp() {
        lenient().when(repository.cantons()).thenReturn(List.of(ESCAZU, SANTA_ANA));
        lenient().when(repository.districts(any())).thenReturn(List.of(SAN_RAFAEL));
    }

    @Test
    void nearestShouldAnswerWithThePlaceAndLoadTheTablesOnce() {
        GeoViews.PlaceView near = service.nearest(9.9172, -84.1349);
        assertEquals("102", near.cantonCode());
        assertEquals("Escazú", near.cantonName());
        assertEquals(null, near.districtCode());
        assertEquals("109", service.nearest(9.935, -84.19).cantonCode());
        verify(repository, times(1)).cantons();
    }

    @Test
    void placesShouldGroupTheDistrictsUnderTheirCanton() {
        GeoViews.PlacesView places = service.places();
        assertEquals(List.of("102", "109"), places.cantons().stream().map(GeoViews.CantonView::code).toList());
        assertEquals("10202", places.cantons().get(0).districts().get(0).code());
        assertEquals(List.of(), places.cantons().get(1).districts());
    }

    @Test
    void invalidCoordinatesShouldGiveTheStableCode() {
        InvalidRequestException error = assertThrows(InvalidRequestException.class, () -> service.nearest(95.0, -84.0));
        assertEquals(GeoErrorCodes.GEO_COORDINATES_INVALID, error.getCode());
        assertThrows(InvalidRequestException.class, () -> service.nearest(null, -84.0));
    }
}
