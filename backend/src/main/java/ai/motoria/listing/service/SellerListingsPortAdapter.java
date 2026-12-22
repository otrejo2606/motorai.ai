package ai.motoria.listing.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.port.SellerListingsPort;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.UUID;

/**
 * Implementation of {@link SellerListingsPort} (add-servicios-carro): read only.
 */
@ApplicationScoped
public class SellerListingsPortAdapter implements SellerListingsPort {

    @Inject
    ListingRepository listingRepository;

    @Override
    @Transactional
    public boolean hasPublishedListing(UUID sellerId) {
        return sellerId != null
                && listingRepository.count("sellerId = ?1 and status = ?2", sellerId, ListingStatus.PUBLISHED) > 0;
    }
}
