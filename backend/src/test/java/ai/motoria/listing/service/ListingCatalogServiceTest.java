package ai.motoria.listing.service;

import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.CatalogMatch;
import ai.motoria.common.port.CatalogMatchRequest;
import ai.motoria.common.port.CatalogPort;
import ai.motoria.common.port.VehicleAttributeSnapshot;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.domain.Fuel;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.domain.TrustLevel;
import ai.motoria.listing.dto.ListingCatalogRequest;
import ai.motoria.listing.exception.ListingInvalidStateException;
import ai.motoria.listing.mapper.ListingMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-catalogo-vehiculos (design D4): the registry text gives the catalog codes, the seller may choose them or leave a
 * text that becomes pending, and nothing ever blocks the listing. Written, not run.
 */
@ExtendWith(MockitoExtension.class)
class ListingCatalogServiceTest {

    @Mock
    CatalogPort catalogPort;

    @Mock
    ListingAccess listingAccess;

    @Mock
    ListingMapper listingMapper;

    @Mock
    VehicleRegistryPort vehicleRegistryPort;

    @org.mockito.Spy
    ListingVehicleViews listingVehicleViews = new ListingVehicleViews();

    @org.junit.jupiter.api.BeforeEach
    void wireListingVehicleViews() {
        listingVehicleViews.vehicleRegistryPort = vehicleRegistryPort;
    }

    @InjectMocks
    ListingCatalogService service;

    private static Listing listing(String brand, String model, Integer year) {
        Listing listing = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, "Title",
                "Description", BigDecimal.valueOf(10000000), "CRC", 50000);
        listing.applyVehicleData(brand, model, year, Fuel.GASOLINE, TrustLevel.REGISTRY_VERIFIED);
        return listing;
    }

    private static VehicleSnapshot vehicle(String style, String vin) {
        return new VehicleSnapshot(UUID.randomUUID(), "CR", "BCD123", VehicleSnapshot.STATUS_VERIFIED, false, null,
                Instant.now(), List.of(new VehicleAttributeSnapshot("STYLE", style, "REGISTRY_DOCUMENT", true),
                new VehicleAttributeSnapshot("VIN", vin, "REGISTRY_DOCUMENT", true)));
    }

    @Test
    void theRegistryTextGivesTheCodesWithStyleAndVin() {
        Listing listing = listing("TOYOTA", "COROLLA", 2020);
        when(catalogPort.match(any())).thenReturn(new CatalogMatch("TOYOTA", "TOYOTA.COROLLA", "TOYOTA.COROLLA.2018.XEI"));

        service.applyRegistry(listing, vehicle("XEI", "JTDBR32E720123456"));

        ArgumentCaptor<CatalogMatchRequest> request = ArgumentCaptor.forClass(CatalogMatchRequest.class);
        verify(catalogPort).match(request.capture());
        assertEquals("XEI", request.getValue().versionText());
        assertEquals("JTDBR32E720123456", request.getValue().vin());
        assertEquals(CatalogMatchRequest.REGISTRY, request.getValue().origin());
        assertEquals("TOYOTA.COROLLA.2018.XEI", listing.getCatalogVersionCode());
    }

    @Test
    void aFailureOfTheCatalogNeverBlocksTheListing() {
        Listing listing = listing("TOYOTA", "COROLLA", 2020);
        when(catalogPort.match(any())).thenThrow(new IllegalStateException("database down"));

        assertDoesNotThrow(() -> service.applyRegistry(listing, null));
        assertNull(listing.getCatalogMakeCode());
    }

    @Test
    void withoutBrandNothingIsMatched() {
        service.applyRegistry(listing(null, null, null), null);
        verify(catalogPort, never()).match(any());
    }

    @Test
    void anUnmatchedRegistryModelKeepsTheChoiceOfTheSeller() {
        Listing listing = listing("TOYOTA", "HILUX", 2019);
        listing.applyCatalogCodes("TOYOTA", "TOYOTA.HILUX", null);

        CatalogMatch merged = ListingCatalogService.merge(listing, new CatalogMatch("TOYOTA", null, null));

        assertEquals(new CatalogMatch("TOYOTA", "TOYOTA.HILUX", null), merged);
    }

    @Test
    void aMatchedRegistryModelKeepsTheVersionOfTheSellerOfThatModel() {
        Listing listing = listing("TOYOTA", "COROLLA", 2020);
        listing.applyCatalogCodes("TOYOTA", "TOYOTA.COROLLA", "TOYOTA.COROLLA.2018.XEI");

        assertEquals(new CatalogMatch("TOYOTA", "TOYOTA.COROLLA", "TOYOTA.COROLLA.2018.XEI"),
                ListingCatalogService.merge(listing, new CatalogMatch("TOYOTA", "TOYOTA.COROLLA", null)));
        assertEquals(new CatalogMatch("TOYOTA", "TOYOTA.YARIS", null),
                ListingCatalogService.merge(listing, new CatalogMatch("TOYOTA", "TOYOTA.YARIS", null)));
    }

    @Test
    void theSellerPicksCodesOrLeavesTheTextOfTheVersion() {
        Listing listing = listing("TOYOTA", "COROLLA", 2020);
        when(listingAccess.find(listing.getId())).thenReturn(listing);
        when(catalogPort.checkSelection("TOYOTA", "TOYOTA.COROLLA", null, 2020))
                .thenReturn(new CatalogMatch("TOYOTA", "TOYOTA.COROLLA", null));
        when(catalogPort.match(any())).thenReturn(new CatalogMatch("TOYOTA", "TOYOTA.COROLLA", null));
        when(vehicleRegistryPort.findVehicle(listing.getVehicleId())).thenReturn(Optional.empty());

        service.choose(listing.getId(), new ListingCatalogRequest("TOYOTA", "TOYOTA.COROLLA", null, null, null,
                "GR Sport"));

        ArgumentCaptor<CatalogMatchRequest> request = ArgumentCaptor.forClass(CatalogMatchRequest.class);
        verify(catalogPort).match(request.capture());
        assertEquals("TOYOTA", request.getValue().makeText());
        assertEquals("COROLLA", request.getValue().modelText());
        assertEquals("GR Sport", request.getValue().versionText());
        assertEquals(CatalogMatchRequest.SELLER, request.getValue().origin());
        assertEquals("TOYOTA.COROLLA", listing.getCatalogModelCode());
        verify(listingAccess).assertOwner(listing);
    }

    @Test
    void anInvalidChoiceIsRejectedAndChangesNothing() {
        Listing listing = listing("TOYOTA", "COROLLA", 2020);
        when(listingAccess.find(listing.getId())).thenReturn(listing);
        when(catalogPort.checkSelection("NISSAN", "TOYOTA.COROLLA", null, 2020))
                .thenThrow(new InvalidRequestException("CATALOG_SELECTION_INVALID", "wrong make"));

        assertThrows(InvalidRequestException.class, () -> service.choose(listing.getId(),
                new ListingCatalogRequest("NISSAN", "TOYOTA.COROLLA", null, null, null, null)));
        assertNull(listing.getCatalogMakeCode());
    }

    @Test
    void theRegistryMakeOverridesTheChoiceOfTheSellerUnderAnotherMake() {
        // OWASP A04: a seller cannot list a Hyundai of the registry as a Toyota Corolla in the search or the fair price.
        Listing listing = listing("HYUNDAI", "CRETA", 2021);
        listing.applyCatalogCodes("TOYOTA", "TOYOTA.COROLLA", "TOYOTA.COROLLA.2020.XEI");

        assertEquals(new CatalogMatch("HYUNDAI", null, null),
                ListingCatalogService.merge(listing, new CatalogMatch("HYUNDAI", null, null)));
    }

    @Test
    void anUnmatchedRegistryMakeKeepsTheChoiceOfTheSeller() {
        Listing listing = listing("CHERY", "TIGGO", 2022);
        listing.applyCatalogCodes("CHERY", "CHERY.TIGGO-7", null);

        assertEquals(new CatalogMatch("CHERY", "CHERY.TIGGO-7", null),
                ListingCatalogService.merge(listing, new CatalogMatch(null, null, null)));
    }

    @Test
    void anotherSellerCannotChooseTheCodesOfAListing() {
        Listing listing = listing("TOYOTA", "COROLLA", 2020);
        when(listingAccess.find(listing.getId())).thenReturn(listing);
        doThrow(new ForbiddenOperationException("LISTING_ACCESS_DENIED", "not the owner"))
                .when(listingAccess).assertOwner(listing);

        assertThrows(ForbiddenOperationException.class, () -> service.choose(listing.getId(),
                new ListingCatalogRequest("TOYOTA", "TOYOTA.COROLLA", null, null, null, null)));
        assertNull(listing.getCatalogMakeCode());
        verify(catalogPort, never()).checkSelection(any(), any(), any(), any());
    }

    @Test
    void onlyADraftCanChangeItsCodes() {
        Listing listing = spy(listing("TOYOTA", "COROLLA", 2020));
        when(listingAccess.find(listing.getId())).thenReturn(listing);
        when(listing.isEditable()).thenReturn(false);

        assertThrows(ListingInvalidStateException.class, () -> service.choose(listing.getId(),
                new ListingCatalogRequest("TOYOTA", "TOYOTA.COROLLA", null, null, null, null)));
        verify(catalogPort, never()).checkSelection(any(), any(), any(), any());
    }
}
