package ai.motoria.coverage.service;

import ai.motoria.coverage.domain.ClaimComponent;
import ai.motoria.coverage.domain.Contract;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.repository.ContractRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** add-respaldo-aliados D12: the listing seal shows only a warranty in force, never «Se vende con garantía». */
class ListingWarrantyServiceTest {

    private final ContractRepository contracts = mock(ContractRepository.class);
    private final UUID listing = UUID.randomUUID();
    private ListingWarrantyService service;

    @BeforeEach
    void setUp() {
        service = new ListingWarrantyService();
        service.contracts = contracts;
    }

    @Test
    void withoutAWarrantyInForceThereIsNoSeal() {
        when(contracts.activeWarrantiesForListings(any(), any())).thenReturn(List.of());
        CoverageViews.PublicListingWarranty view = service.forListing(listing);
        assertFalse(view.active());
        assertTrue(service.listingsWithWarranty(List.of(listing)).isEmpty());
    }

    @Test
    void anActiveWarrantyWithNumberStartAndChannelShowsTheSeal() {
        Instant start = Instant.now().minus(Duration.ofDays(1));
        Contract contract = Contract.issue(CoverageProduct.WARRANTY, UUID.randomUUID(), null, UUID.randomUUID(), null,
                "GAR-1", start, start.plus(Duration.ofDays(180)), "WhatsApp 7000-0002",
                new Contract.Terms(6, EnumSet.of(ClaimComponent.ENGINE, ClaimComponent.TRANSMISSION), null, null, "USD",
                        30, 1000, null, null));
        contract.describeVehicle(listing, "Toyota RAV4", null);
        when(contracts.activeWarrantiesForListings(any(), any())).thenReturn(List.of(contract));
        CoverageViews.PublicListingWarranty view = service.forListing(listing);
        assertTrue(view.active());
        assertEquals(6, view.planMonths());
        assertEquals(List.of(ClaimComponent.ENGINE, ClaimComponent.TRANSMISSION), view.components());
        assertEquals(List.of(listing), service.listingsWithWarranty(List.of(listing)));
        contract.cancel();
        assertFalse(service.forListing(listing).active(), "a cancelled warranty hides the seal at once");
    }
}
