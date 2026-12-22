package ai.motoria.listing.service;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.GeoPlace;
import ai.motoria.common.port.GeoPlacePort;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.domain.ListingPlace;
import ai.motoria.listing.domain.Province;
import ai.motoria.listing.domain.Transmission;
import ai.motoria.listing.dto.UpdateListingRequest;
import ai.motoria.listing.event.ListingEventProducer;
import ai.motoria.listing.exception.ListingErrorCodes;
import ai.motoria.listing.mapper.ListingMapper;
import ai.motoria.listing.repository.ListingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * add-ubicacion-cercania: el vendedor elige cantón (y distrito) de la provincia del anuncio; se guarda solo el punto
 * aproximado del lugar. Sin cantón en la actualización se conserva mientras la provincia no cambie.
 */
@ExtendWith(MockitoExtension.class)
class ListingPlaceUpdateTest {

    static final GeoPlace ESCAZU = new GeoPlace("SAN_JOSE", "102", "Escazú", null, null, 9.91666667, -84.13333333);
    static final GeoPlace SAN_RAFAEL = new GeoPlace("SAN_JOSE", "102", "Escazú", "10202", "San Rafael", 9.93, -84.14);

    @Mock
    ListingRepository listingRepository;

    @Mock
    ListingMapper listingMapper;

    @Mock
    ListingEventProducer listingEventProducer;

    @Mock
    VehicleRegistryPort vehicleRegistryPort;

    @Mock
    ListingAccess listingAccess;

    @Mock
    ListingCatalogService listingCatalogService;

    @Mock
    GeoPlacePort geoPlacePort;

    @org.mockito.Spy
    ListingVehicleViews listingVehicleViews = new ListingVehicleViews();

    @org.junit.jupiter.api.BeforeEach
    void wireListingVehicleViews() {
        listingVehicleViews.vehicleRegistryPort = vehicleRegistryPort;
    }

    @InjectMocks
    ListingPersistenceService service;

    Listing listing;

    @BeforeEach
    void setUp() {
        service.defaultCurrency = "CRC";
        listing = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, "Title",
                "Description", BigDecimal.valueOf(10000), "CRC", 15000);
        when(listingAccess.find(listing.getId())).thenReturn(listing);
        lenient().when(vehicleRegistryPort.findVehicle(listing.getVehicleId())).thenReturn(Optional.empty());
        lenient().when(geoPlacePort.find("102", null)).thenReturn(Optional.of(ESCAZU));
        lenient().when(geoPlacePort.find("102", "10202")).thenReturn(Optional.of(SAN_RAFAEL));
        lenient().when(geoPlacePort.find("999", null)).thenReturn(Optional.empty());
    }

    @Test
    void theCantonShouldBeStoredWithItsApproximatePoint() {
        service.applyUpdate(listing.getId(), update(Province.SAN_JOSE, "102", null), null);

        ListingPlace place = listing.getPlace().orElseThrow();
        assertEquals("102", place.getCantonCode());
        assertNull(place.getDistrictCode());
        assertEquals("Escazú", place.getCantonName());
        assertEquals(new BigDecimal("9.91667"), place.getApproxLatitude());
        assertEquals(new BigDecimal("-84.13333"), place.getApproxLongitude());
    }

    @Test
    void aDistrictShouldBeStoredWithItsCanton() {
        service.applyUpdate(listing.getId(), update(Province.SAN_JOSE, "102", "10202"), null);

        ListingPlace place = listing.getPlace().orElseThrow();
        assertEquals("10202", place.getDistrictCode());
        assertEquals("San Rafael", place.getDistrictName());
        assertEquals(new BigDecimal("9.93000"), place.getApproxLatitude());
    }

    @Test
    void anAbsentCantonShouldKeepThePlaceOfTheSameProvinceAndClearItOtherwise() {
        service.applyUpdate(listing.getId(), update(Province.SAN_JOSE, "102", null), null);
        service.applyUpdate(listing.getId(), update(Province.SAN_JOSE, null, null), null);
        assertEquals("102", listing.getPlace().orElseThrow().getCantonCode());

        service.applyUpdate(listing.getId(), update(Province.HEREDIA, null, null), null);
        assertTrue(listing.getPlace().isEmpty());
    }

    @Test
    void aCantonOfAnotherProvinceOrUnknownShouldBeRejected() {
        InvalidRequestException mismatch = assertThrows(InvalidRequestException.class,
                () -> service.applyUpdate(listing.getId(), update(Province.CARTAGO, "102", null), null));
        assertEquals(ListingErrorCodes.LISTING_PLACE_PROVINCE_MISMATCH, mismatch.getCode());

        InvalidRequestException unknown = assertThrows(InvalidRequestException.class,
                () -> service.applyUpdate(listing.getId(), update(Province.SAN_JOSE, "999", null), null));
        assertEquals(ListingErrorCodes.LISTING_PLACE_UNKNOWN, unknown.getCode());
    }

    private static UpdateListingRequest update(Province province, String canton, String district) {
        return new UpdateListingRequest(BigDecimal.valueOf(12000), "CRC", 15000, province, Transmission.MANUAL, null,
                false, "Title", "Description", null, null, null, null, null, canton, district);
    }
}
