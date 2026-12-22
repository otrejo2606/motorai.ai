package ai.motoria.listing.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.port.ListingSegmentPort;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * {@link ListingSegmentPort} of the listing module (add-gama-alta-coleccion): the high-end module reads the facts of a
 * listing, writes back the segments its rules decided and gets the seller's WhatsApp for a verified buyer.
 */
@ApplicationScoped
public class ListingSegmentPortAdapter implements ListingSegmentPort {

    static final List<ListingStatus> ACTIVE = List.of(ListingStatus.DRAFT, ListingStatus.PENDING_REVIEW,
            ListingStatus.PUBLISHED);

    @Inject
    ListingRepository listingRepository;

    @Inject
    ListingContactService contactService;

    @Override
    @Transactional
    public Optional<Facts> facts(UUID listingId) {
        if (listingId == null) {
            return Optional.empty();
        }
        return listingRepository.findByIdOptional(listingId).map(ListingSegmentPortAdapter::toFacts);
    }

    @Override
    @Transactional
    public List<UUID> activeListingIds(UUID after, int max) {
        String query = "select l.id from Listing l where l.status in :active"
                + (after == null ? "" : " and l.id > :after") + " order by l.id";
        var typed = listingRepository.getEntityManager().createQuery(query, UUID.class)
                .setParameter("active", ACTIVE);
        if (after != null) {
            typed.setParameter("after", after);
        }
        return typed.setMaxResults(max).getResultList();
    }

    @Override
    @Transactional
    public void applySegment(UUID listingId, boolean highEnd, boolean collection, boolean priceOnRequest) {
        listingRepository.findByIdOptional(listingId)
                .ifPresent(listing -> listing.applySegment(highEnd, collection, priceOnRequest));
    }

    @Override
    public String sellerWhatsappUrl(UUID listingId) {
        return contactService.verifiedBuyerWhatsappUrl(listingId, null, null);
    }

    static Facts toFacts(Listing listing) {
        return new Facts(listing.getId(), listing.getSellerId(), listing.getStatus().name(),
                listing.getCategory() == null ? null : listing.getCategory().name(), listing.getTitle(),
                listing.getBrand(), listing.getModel(), listing.getCatalogMakeCode(), listing.getCatalogModelCode(),
                listing.getCatalogVersionCode(), listing.getPrice(), listing.getCurrency(), listing.getModelYear(),
                listing.getMileage(), listing.getPublicCode(),
                listing.getProvince() == null ? null : listing.getProvince().name());
    }
}
