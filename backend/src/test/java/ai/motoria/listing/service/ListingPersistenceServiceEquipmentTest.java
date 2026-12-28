package ai.motoria.listing.service;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.domain.BodyType;
import ai.motoria.listing.domain.DeclaredEquipment;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.domain.Province;
import ai.motoria.listing.domain.TechnicalSpecs;
import ai.motoria.listing.domain.Transmission;
import ai.motoria.listing.domain.VehicleCondition;
import ai.motoria.listing.domain.VehicleFeature;
import ai.motoria.listing.dto.ListingEquipmentRequest;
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
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Equipment block on update (add-caracteristicas-vehiculo, design D4): absent keeps it, present replaces it, invalid
 * leaves the listing untouched.
 */
@ExtendWith(MockitoExtension.class)
class ListingPersistenceServiceEquipmentTest {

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
        listing.updateEquipment(new DeclaredEquipment(List.of(VehicleFeature.SUNROOF), "Winch", true, true,
                new TechnicalSpecs(BodyType.SEDAN, null, null, null, null, null, null, 4, null, null, null, null, null,
                        null, null)));
        when(listingAccess.find(listing.getId())).thenReturn(listing);
        lenient().when(vehicleRegistryPort.findVehicle(listing.getVehicleId())).thenReturn(Optional.empty());
    }

    @Test
    void anAbsentBlockShouldKeepTheDeclaredEquipment() {
        service.applyUpdate(listing.getId(), update(null), null);

        assertEquals(List.of(VehicleFeature.SUNROOF), listing.getFeatures());
        assertEquals("Winch", listing.getFeaturesExtra());
        assertEquals(Boolean.TRUE, listing.getTaxPaid());
        assertEquals(BodyType.SEDAN, listing.getTechnicalSpecs().bodyType());
        assertEquals(4, listing.getTechnicalSpecs().doors());
    }

    @Test
    void aPresentBlockShouldReplaceTheDeclaredEquipment() {
        ListingEquipmentRequest equipment = new ListingEquipmentRequest(List.of("RADIO"), null, null, false, "SUV",
                "AWD", null, null, null, null, null, null, null, null, null, null, null, null, null);

        service.applyUpdate(listing.getId(), update(equipment), null);

        assertEquals(List.of(VehicleFeature.RADIO), listing.getFeatures());
        assertEquals(null, listing.getFeaturesExtra());
        assertEquals(null, listing.getTaxPaid());
        assertEquals(Boolean.FALSE, listing.getInspectionCurrent());
        assertEquals(BodyType.SUV, listing.getTechnicalSpecs().bodyType());
        assertEquals(null, listing.getTechnicalSpecs().doors());
        verify(listingEventProducer).listingUpdated(listing);
    }

    @Test
    void anInvalidBlockShouldLeaveTheListingUntouched() {
        ListingEquipmentRequest equipment = new ListingEquipmentRequest(List.of("WARP_DRIVE"), null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null);

        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> service.applyUpdate(listing.getId(), update(equipment), null));

        assertEquals(ListingErrorCodes.LISTING_FEATURE_UNKNOWN, exception.getCode());
        assertEquals("Title", listing.getTitle());
        assertEquals(List.of(VehicleFeature.SUNROOF), listing.getFeatures());
        verify(listingEventProducer, never()).listingUpdated(any());
    }

    @Test
    void anUpdateShouldStoreTheSaleTermsAndThePlateDigit() {
        when(vehicleRegistryPort.findVehicle(listing.getVehicleId())).thenReturn(Optional.of(new VehicleSnapshot(
                listing.getVehicleId(), "CR", "BCD127", "REGISTRY_VERIFIED", false, null, null, List.of())));

        service.applyUpdate(listing.getId(), update(null, true, "VERY_GOOD"), null);

        assertEquals(Boolean.TRUE, listing.getAcceptsTradeIn());
        assertEquals(VehicleCondition.VERY_GOOD, listing.getCondition());
        assertEquals(7, listing.getPlateLastDigit());
    }

    @Test
    void anUnknownConditionShouldLeaveTheListingUntouched() {
        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> service.applyUpdate(listing.getId(), update(null, true, "LIKE_NEW"), null));

        assertEquals(ListingErrorCodes.LISTING_CONDITION_UNKNOWN, exception.getCode());
        assertEquals(List.of("LIKE_NEW"), exception.getDetails());
        assertEquals("Title", listing.getTitle());
        assertNull(listing.getAcceptsTradeIn());
        verify(listingEventProducer, never()).listingUpdated(any());
    }

    private static UpdateListingRequest update(ListingEquipmentRequest equipment) {
        return update(equipment, null, null);
    }

    private static UpdateListingRequest update(ListingEquipmentRequest equipment, Boolean acceptsTradeIn, String condition) {
        return new UpdateListingRequest(BigDecimal.valueOf(12000), "CRC", 16000, Province.HEREDIA, Transmission.MANUAL,
                null, false, "New title", "New description", equipment, acceptsTradeIn, condition, null, null);
    }
}
