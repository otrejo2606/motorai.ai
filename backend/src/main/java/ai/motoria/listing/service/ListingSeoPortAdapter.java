package ai.motoria.listing.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.port.ListingSeoPort;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingPhoto;
import ai.motoria.listing.repository.ListingRepository;
import ai.motoria.listing.repository.ListingSeoQueries;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Implementation of {@link ListingSeoPort} owned by the listing module (add-seo-portal).
 */
@ApplicationScoped
public class ListingSeoPortAdapter implements ListingSeoPort {

    static final int MAX_LIST = 200;

    @Inject
    ListingRepository listingRepository;

    @Inject
    ListingSeoQueries queries;

    @Override
    @Transactional
    public Optional<SeoListing> published(UUID listingId) {
        if (listingId == null) {
            return Optional.empty();
        }
        return listingRepository.findByIdOptional(listingId)
                .filter(listing -> listing.getStatus() == ListingStatus.PUBLISHED)
                .map(listing -> toView(listing, keysOf(List.of(listing.getId())).get(listing.getId())));
    }

    @Override
    @Transactional
    public List<SeoListing> publishedList(String makeKey, String modelKey, String province, int limit) {
        List<UUID> ids = queries.publishedIds(makeKey, modelKey, province, Math.max(1, Math.min(limit, MAX_LIST)));
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<UUID, Listing> listings = listingRepository.findByIds(ids).stream()
                .collect(Collectors.toMap(Listing::getId, Function.identity()));
        Map<UUID, ListingSeoQueries.KeyRow> keys = keysOf(ids);
        return ids.stream()
                .map(listings::get)
                .filter(listing -> listing != null && listing.getStatus() == ListingStatus.PUBLISHED)
                .map(listing -> toView(listing, keys.get(listing.getId())))
                .toList();
    }

    @Override
    @Transactional
    public List<SeoListing> publishedInCategories(List<String> categories, int limit) {
        if (categories == null || categories.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = queries.publishedIdsInCategories(categories, Math.max(1, Math.min(limit, MAX_LIST)));
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<UUID, Listing> listings = listingRepository.findByIds(ids).stream()
                .collect(Collectors.toMap(Listing::getId, Function.identity()));
        Map<UUID, ListingSeoQueries.KeyRow> keys = keysOf(ids);
        return ids.stream()
                .map(listings::get)
                .filter(listing -> listing != null && listing.getStatus() == ListingStatus.PUBLISHED)
                .map(listing -> toView(listing, keys.get(listing.getId())))
                .toList();
    }

    @Override
    @Transactional
    public List<SeoModelCount> modelCounts() {
        return queries.modelCounts().stream()
                .map(row -> new SeoModelCount(row.makeKey(), row.modelKey(), row.brand().trim(), row.model().trim(),
                        row.listings()))
                .toList();
    }

    @Override
    @Transactional
    public List<SeoProvinceCount> provinceCounts() {
        return queries.provinceCounts().entrySet().stream()
                .map(entry -> new SeoProvinceCount(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparingLong(SeoProvinceCount::listings).reversed()
                        .thenComparing(SeoProvinceCount::province))
                .toList();
    }

    @Override
    @Transactional
    public List<SeoSitemapEntry> sitemapEntries(int limit) {
        return queries.sitemap(Math.max(1, limit)).stream()
                .map(row -> new SeoSitemapEntry(row.id(), row.updatedAt()))
                .toList();
    }

    private Map<UUID, ListingSeoQueries.KeyRow> keysOf(List<UUID> ids) {
        Map<UUID, ListingSeoQueries.KeyRow> keys = new HashMap<>();
        for (ListingSeoQueries.KeyRow row : queries.keys(ids)) {
            keys.put(row.id(), row);
        }
        return keys;
    }

    static SeoListing toView(Listing listing, ListingSeoQueries.KeyRow keys) {
        Instant now = Instant.now();
        List<String> photos = listing.getPhotos().stream()
                .filter(photo -> photo.getPublicUrl() != null)
                .sorted(Comparator.comparingInt(ListingSeoPortAdapter::slotPosition))
                .map(ListingPhoto::getPublicUrl)
                .toList();
        return new SeoListing(
                listing.getId(),
                listing.getTitle(),
                listing.getDescription(),
                listing.getBrand(),
                listing.getModel(),
                keys == null ? null : keys.makeKey(),
                keys == null ? null : keys.modelKey(),
                listing.getModelYear(),
                listing.getMileage(),
                // add-gama-alta-coleccion: «Precio a consultar» never reaches the SEO pages.
                listing.isPriceOnRequest() ? null : listing.getPrice(),
                listing.getCurrency(),
                listing.getProvince() == null ? null : listing.getProvince().name(),
                listing.getTransmission() == null ? null : listing.getTransmission().name(),
                listing.getFuel() == null ? null : listing.getFuel().name(),
                listing.activeCertificationLevel(now).map(Enum::name).orElse(null),
                listing.getUpdatedAt(),
                photos);
    }

    private static int slotPosition(ListingPhoto photo) {
        int index = ListingPromotionPortAdapter.SLOT_ORDER.indexOf(photo.getSlot());
        return index < 0 ? ListingPromotionPortAdapter.SLOT_ORDER.size() : index;
    }
}
