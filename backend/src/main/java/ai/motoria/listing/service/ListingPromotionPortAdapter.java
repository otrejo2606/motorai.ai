package ai.motoria.listing.service;

import ai.motoria.common.port.ListingPromotionPort;
import ai.motoria.common.port.ListingPromotionSnapshot;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingPhoto;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implementation of {@link ListingPromotionPort} owned by the listing module (add-promocion-redes).
 */
@ApplicationScoped
public class ListingPromotionPortAdapter implements ListingPromotionPort {

    /** Protocol order of the photo slots (V3), so that the cover comes first. */
    static final List<String> SLOT_ORDER = List.of("FRONT", "REAR", "LEFT", "RIGHT", "FRONT_LEFT", "FRONT_RIGHT",
            "REAR_LEFT", "REAR_RIGHT", "INTERIOR_FRONT", "INTERIOR_REAR", "DASHBOARD_ODOMETER", "ENGINE", "TIRES", "VIN");

    @Inject
    ListingRepository listingRepository;

    @Override
    @Transactional
    public Optional<ListingPromotionSnapshot> find(UUID listingId) {
        if (listingId == null) {
            return Optional.empty();
        }
        return listingRepository.findByIdOptional(listingId).map(ListingPromotionPortAdapter::toSnapshot);
    }

    @Override
    @Transactional
    public void featureUntil(UUID listingId, Instant until) {
        listingRepository.findByIdOptional(listingId, LockModeType.PESSIMISTIC_WRITE)
                .orElseThrow(() -> new IllegalStateException("Listing not found: " + listingId))
                .featureUntil(until);
    }

    @Override
    @Transactional
    public List<UUID> roundupCandidates(String theme, java.math.BigDecimal maxPrice, String currency, int limit) {
        Instant now = Instant.now();
        String condition = switch (theme) {
            case "CERTIFIED_WEEK" -> "l.certifiedUntil > :now";
            case "UNDER_BUDGET" -> "l.price <= :maxPrice and l.currency = :currency";
            case "NEW_THIS_WEEK" -> "l.publishedAt > :since";
            default -> throw new IllegalArgumentException("Unknown theme " + theme);
        };
        var query = listingRepository.getEntityManager().createQuery("""
                select l.id from Listing l
                where l.status = ai.motoria.common.domain.ListingStatus.PUBLISHED
                  and exists (select p.id from ListingPhoto p where p.listing = l and p.publicUrl is not null)
                  and""" + " " + condition + " order by l.publishedAt desc", UUID.class);
        switch (theme) {
            case "CERTIFIED_WEEK" -> query.setParameter("now", now);
            case "UNDER_BUDGET" -> query.setParameter("maxPrice", maxPrice).setParameter("currency", currency);
            default -> query.setParameter("since", now.minus(java.time.Duration.ofDays(7)));
        }
        return query.setMaxResults(limit).getResultList();
    }

    static ListingPromotionSnapshot toSnapshot(Listing listing) {
        Instant now = Instant.now();
        List<ListingPromotionSnapshot.Photo> photos = listing.getPhotos().stream()
                .filter(photo -> photo.getPublicUrl() != null)
                .sorted(Comparator.comparingInt(ListingPromotionPortAdapter::slotPosition))
                .map(photo -> new ListingPromotionSnapshot.Photo(photo.getSlot(), photo.getMediaId(), photo.getPublicUrl()))
                .toList();
        return new ListingPromotionSnapshot(
                listing.getId(),
                listing.getSellerId(),
                listing.getStatus(),
                listing.getCountryCode(),
                listing.getTitle(),
                listing.getBrand(),
                listing.getModel(),
                listing.getModelYear(),
                listing.getMileage(),
                // add-gama-alta-coleccion: «Precio a consultar» is never published in social posts.
                listing.isPriceOnRequest() ? null : listing.getPrice(),
                listing.getCurrency(),
                listing.getProvince() == null ? null : listing.getProvince().name(),
                listing.getTransmission() == null ? null : listing.getTransmission().name(),
                listing.getFuel() == null ? null : listing.getFuel().name(),
                listing.activeCertificationLevel(now).map(Enum::name).orElse(null),
                listing.featuredUntil(now).orElse(null),
                photos);
    }

    private static int slotPosition(ListingPhoto photo) {
        int index = SLOT_ORDER.indexOf(photo.getSlot());
        return index < 0 ? SLOT_ORDER.size() : index;
    }
}
