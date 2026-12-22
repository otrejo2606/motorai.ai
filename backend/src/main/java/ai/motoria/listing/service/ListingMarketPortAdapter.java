package ai.motoria.listing.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.port.ListingMarketPort;
import ai.motoria.common.port.MarketListing;
import ai.motoria.common.port.MarketQuery;
import ai.motoria.listing.domain.CertificationLevel;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.TechnicalSpecs;
import ai.motoria.listing.domain.VehicleFeature;
import ai.motoria.listing.mapper.ListingMapper;
import ai.motoria.listing.repository.ListingMarketSql;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implementation of {@link ListingMarketPort} owned by the listing module (add-comparador-precio, design D2). Read only.
 * Only PUBLISHED and SOLD listings leave the module; the certification travels only while it is valid.
 * {@code sponsored} is the paid featured placement of add-promocion-redes, only while it lasts: the buyer sees the
 * label, and the recommendation rules never read it (design D7).
 */
@ApplicationScoped
public class ListingMarketPortAdapter implements ListingMarketPort {

    /** Most ids accepted in one read, whatever the caller asks. */
    static final int MAX_LIMIT = 200;

    @Inject
    ListingRepository listingRepository;

    @Inject
    ListingMapper listingMapper;

    @Override
    @Transactional
    public Optional<MarketListing> findListing(UUID listingId) {
        if (listingId == null) {
            return Optional.empty();
        }
        return listingRepository.findByIdOptional(listingId)
                .filter(listing -> listing.getStatus() == ListingStatus.PUBLISHED
                        || listing.getStatus() == ListingStatus.SOLD)
                .map(this::toMarket);
    }

    @Override
    @Transactional
    public List<MarketListing> findPublished(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<UUID> distinct = ids.stream().filter(id -> id != null).distinct().limit(MAX_LIMIT).toList();
        return listingRepository.findByIds(distinct).stream()
                .filter(listing -> listing.getStatus() == ListingStatus.PUBLISHED)
                .map(this::toMarket)
                .toList();
    }

    @Override
    @Transactional
    public List<MarketListing> search(MarketQuery query) {
        int limit = Math.max(1, Math.min(query.limit(), MAX_LIMIT));
        List<UUID> ids = new ArrayList<>(listingRepository.marketIds(ListingMarketSql.published(query), limit));
        if (query.includeSold()) {
            ids.addAll(listingRepository.marketIds(ListingMarketSql.sold(query), limit));
        }
        return listingRepository.findByIds(ids).stream().map(this::toMarket).toList();
    }

    MarketListing toMarket(Listing listing) {
        Instant now = Instant.now();
        Optional<CertificationLevel> certification = listing.activeCertificationLevel(now);
        TechnicalSpecs specs = listing.getTechnicalSpecs();
        String cover = listingMapper.toSummary(listing).coverPhotoUrl();
        return new MarketListing(
                listing.getId(),
                listing.getStatus().name(),
                listing.getCountryCode(),
                code(listing.getCategory()),
                listing.getTitle(),
                listing.getBrand(),
                listing.getModel(),
                listing.getModelYear(),
                listing.getMileage(),
                // «Precio a consultar»: the market reads are public (fair price, comparison, assistant).
                listing.publicPrice(),
                listing.getCurrency(),
                code(specs.bodyType()),
                code(listing.getFuel()),
                code(listing.getTransmission()),
                code(specs.drivetrain()),
                code(specs.usage()),
                code(listing.getProvince()),
                specs.doors(),
                specs.seats(),
                specs.engineDisplacementCc(),
                code(specs.origin()),
                code(listing.getCondition()),
                listing.getTaxPaid(),
                listing.getInspectionCurrent(),
                listing.isNegotiable(),
                code(listing.getTrustLevel()),
                listing.getFeatures().stream().map(VehicleFeature::name).toList(),
                certification.map(Enum::name).orElse(null),
                certification.map(CertificationLevel::rank).orElse(0),
                certification.isPresent() ? listing.getInspectionId() : null,
                listing.isFeatured(now),
                cover,
                listing.getPublishedAt(),
                listing.getUpdatedAt(),
                listing.getCatalogModelCode(),
                listing.getCatalogVersionCode());
    }

    private static String code(Enum<?> value) {
        return value == null ? null : value.name();
    }
}
