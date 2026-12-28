package ai.motoria.coverage.service;

import ai.motoria.coverage.domain.Contract;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.repository.ContractRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * The warranty seal of a listing (add-respaldo-aliados, design D12): only a warranty really in force — a contract with
 * number, start date and claims channel, within its dates — shows it. A warranty that would apply after a sale (the
 * «Se vende con garantía» of D11) or a request in quote never does.
 */
@ApplicationScoped
public class ListingWarrantyService {

    @Inject
    ContractRepository contracts;

    @Transactional
    public CoverageViews.PublicListingWarranty forListing(UUID listingId) {
        Instant now = Instant.now();
        return contracts.activeWarrantiesForListings(List.of(listingId), now).stream()
                .filter(contract -> contract.inForceAt(now)).findFirst()
                .map(contract -> new CoverageViews.PublicListingWarranty(listingId, true, contract.getEndsAt(),
                        contract.getPlanMonths(), CoverageViewMapper.components(contract)))
                .orElseGet(() -> new CoverageViews.PublicListingWarranty(listingId, false, null, null, List.of()));
    }

    /** For listing cards: ids of the listings with a warranty in force. */
    @Transactional
    public List<UUID> listingsWithWarranty(Collection<UUID> listingIds) {
        Instant now = Instant.now();
        return contracts.activeWarrantiesForListings(listingIds, now).stream().filter(contract -> contract.inForceAt(now))
                .map(Contract::getListingId).distinct().toList();
    }
}
