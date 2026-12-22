package ai.motoria.listing.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.listing.domain.BodyType;
import ai.motoria.listing.domain.Fuel;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.dto.ListingSummaryResponse;
import ai.motoria.listing.mapper.ListingMapper;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Showcase «Gama alta y colección» (add-gama-alta-coleccion): published listings of a segment, newest first, with the
 * quick types of the page. The segments are decided by the high-end module and stored on the listing.
 */
@ApplicationScoped
public class ListingShowcaseService {

    /** «Menos de 30 000 km». */
    public static final int LOW_MILEAGE_KM = 30_000;

    public enum Segment { HIGH_END, COLLECTION }

    /** Quick types of the showcase; each one is a condition on the listing. */
    public enum ShowcaseType {
        SUV_LUXURY("l.bodyType in (:suv)"),
        EXECUTIVE_SEDAN("l.bodyType = :sedan"),
        SPORTS("l.bodyType in (:sports)"),
        HYBRID_ELECTRIC("l.fuel in (:electrified)"),
        FULL_PICKUP("l.bodyType = :pickup"),
        LOW_MILEAGE("l.mileage < :lowMileage");

        final String condition;

        ShowcaseType(String condition) {
            this.condition = condition;
        }
    }

    @Inject
    ListingRepository listingRepository;

    @Inject
    ListingMapper listingMapper;

    @Transactional
    public PageResponse<ListingSummaryResponse> page(Segment segment, ShowcaseType type, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 48);
        String where = where(segment, type);
        var em = listingRepository.getEntityManager();
        var count = em.createQuery("select count(l) from Listing l where " + where, Long.class);
        var ids = em.createQuery("select l.id from Listing l where " + where
                + " order by l.publishedAt desc nulls last, l.id", java.util.UUID.class);
        bind(count, type);
        bind(ids, type);
        count.setParameter("published", ListingStatus.PUBLISHED);
        ids.setParameter("published", ListingStatus.PUBLISHED);
        long total = count.getSingleResult();
        List<java.util.UUID> pageIds = ids.setFirstResult(safePage * safeSize).setMaxResults(safeSize).getResultList();
        Map<java.util.UUID, Listing> byId = new java.util.HashMap<>();
        listingRepository.findByIds(pageIds).forEach(listing -> byId.put(listing.getId(), listing));
        List<ListingSummaryResponse> items = pageIds.stream().map(byId::get).filter(java.util.Objects::nonNull)
                .map(listingMapper::toSummary).toList();
        return new PageResponse<>(items, safePage, safeSize, total);
    }

    /** How many published listings of the segment each quick type has (the chips show it). */
    @Transactional
    public Map<ShowcaseType, Long> counts(Segment segment) {
        Map<ShowcaseType, Long> counts = new EnumMap<>(ShowcaseType.class);
        var em = listingRepository.getEntityManager();
        for (ShowcaseType type : ShowcaseType.values()) {
            var count = em.createQuery("select count(l) from Listing l where " + where(segment, type), Long.class);
            bind(count, type);
            count.setParameter("published", ListingStatus.PUBLISHED);
            counts.put(type, count.getSingleResult());
        }
        return counts;
    }

    static String where(Segment segment, ShowcaseType type) {
        String base = "l.status = :published and "
                + (segment == Segment.COLLECTION ? "l.collection = true" : "l.highEnd = true and l.collection = false");
        return type == null ? base : base + " and " + type.condition;
    }

    private static void bind(jakarta.persistence.Query query, ShowcaseType type) {
        if (type == null) {
            return;
        }
        switch (type) {
            case SUV_LUXURY -> query.setParameter("suv", List.of(BodyType.SUV, BodyType.CROSSOVER));
            case EXECUTIVE_SEDAN -> query.setParameter("sedan", BodyType.SEDAN);
            case SPORTS -> query.setParameter("sports", List.of(BodyType.COUPE, BodyType.CONVERTIBLE));
            case HYBRID_ELECTRIC -> query.setParameter("electrified",
                    List.of(Fuel.HYBRID, Fuel.PLUG_IN_HYBRID, Fuel.ELECTRIC));
            case FULL_PICKUP -> query.setParameter("pickup", BodyType.PICKUP);
            case LOW_MILEAGE -> query.setParameter("lowMileage", LOW_MILEAGE_KM);
        }
    }
}
