package ai.motoria.listing.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.port.AgencyEntitlementPort;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.exception.ListingErrorCodes;
import ai.motoria.listing.repository.ListingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** add-integracion-omniabrain D2: a suspended agency publishes nothing new; a plan caps its active listings. */
class AgencyEntitlementGuardTest {

    private final UUID dealer = UUID.randomUUID();
    private AgencyEntitlementGuard guard;
    private AgencyEntitlementPort port;
    private ListingRepository repository;

    @BeforeEach
    void setUp() {
        guard = new AgencyEntitlementGuard();
        port = mock(AgencyEntitlementPort.class);
        repository = mock(ListingRepository.class);
        guard.entitlements = port;
        guard.listingRepository = repository;
    }

    private Listing draft() {
        return Listing.create(dealer, UUID.randomUUID(), "CR", ListingCategory.CAR, "Title", "Description",
                BigDecimal.valueOf(10000000), "CRC", 50000);
    }

    private void entitlement(String status, Integer max) {
        when(port.find(dealer)).thenReturn(Optional.of(new AgencyEntitlementPort.Entitlement("CT-1", status, "PRO", max,
                Instant.parse("2027-01-01T00:00:00Z"))));
    }

    @Test
    void withoutContractOrIntegrationNothingIsRestricted() {
        when(port.find(dealer)).thenReturn(Optional.empty());
        assertDoesNotThrow(() -> guard.assertCanPublish(draft()));
    }

    @Test
    void suspendedOrEndedAgencyCannotPublishANewListing() {
        entitlement("SUSPENDED", null);
        assertEquals(ListingErrorCodes.LISTING_AGENCY_CONTRACT_INACTIVE,
                assertThrows(BusinessRuleException.class, () -> guard.assertCanPublish(draft())).getCode());
        entitlement("ENDED", null);
        assertThrows(BusinessRuleException.class, () -> guard.assertCanPublish(draft()));
    }

    @Test
    void planLimitCountsListingsInReviewOrPublished() {
        entitlement("ACTIVE", 3);
        when(repository.count(anyString(), any(Object[].class))).thenReturn(2L);
        assertDoesNotThrow(() -> guard.assertCanPublish(draft()));
        when(repository.count(anyString(), any(Object[].class))).thenReturn(3L);
        assertEquals(ListingErrorCodes.LISTING_AGENCY_PLAN_LIMIT,
                assertThrows(BusinessRuleException.class, () -> guard.assertCanPublish(draft())).getCode());
    }
}
