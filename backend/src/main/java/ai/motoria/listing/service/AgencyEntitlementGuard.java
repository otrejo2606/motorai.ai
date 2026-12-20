package ai.motoria.listing.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.port.AgencyEntitlementPort;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.exception.ListingErrorCodes;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;

/**
 * Rights of an agency according to its contract in OmniaBrain (add-integracion-omniabrain, design D2). A suspended or
 * ended agency cannot publish a NEW listing (one never published); the listings already published stay visible. A plan
 * limit caps the listings in review or published at once. Without integration or without a registered contract nothing
 * is restricted.
 */
@ApplicationScoped
public class AgencyEntitlementGuard {

    static final List<ListingStatus> ACTIVE = List.of(ListingStatus.PENDING_REVIEW, ListingStatus.PUBLISHED);

    @Inject
    AgencyEntitlementPort entitlements;

    @Inject
    ListingRepository listingRepository;

    public void assertCanPublish(Listing listing) {
        if (listing.getPublishedAt() != null) {
            return;
        }
        entitlements.find(listing.getSellerId()).ifPresent(entitlement -> {
            if (!entitlement.canPublishNew()) {
                throw new BusinessRuleException(ListingErrorCodes.LISTING_AGENCY_CONTRACT_INACTIVE,
                        "The agency contract is " + entitlement.status() + ": no new listings can be published");
            }
            if (entitlement.maxListings() != null) {
                long active = listingRepository.count("sellerId = ?1 and status in ?2 and id <> ?3",
                        listing.getSellerId(), ACTIVE, listing.getId());
                if (!entitlement.withinLimit(active)) {
                    throw new BusinessRuleException(ListingErrorCodes.LISTING_AGENCY_PLAN_LIMIT,
                            "The agency plan allows " + entitlement.maxListings() + " listings at once");
                }
            }
        });
    }
}
