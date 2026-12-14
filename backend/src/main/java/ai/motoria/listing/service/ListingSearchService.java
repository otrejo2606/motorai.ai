package ai.motoria.listing.service;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.listing.domain.ListingFilter;
import ai.motoria.listing.domain.ListingSort;
import ai.motoria.listing.dto.ListingFacetsResponse;
import ai.motoria.listing.dto.ListingSearchRequest;
import ai.motoria.listing.dto.ListingSummaryResponse;
import ai.motoria.listing.mapper.ListingMapper;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Public search (design D9 of add-mvp-placa-publicacion and add-busqueda-dinamica): only PUBLISHED listings,
 * multi-value filters, sort, pages from 0 and live facets. The query string is validated by
 * {@link ListingSearchParser} before any query runs.
 */
@ApplicationScoped
public class ListingSearchService {

    @Inject
    ListingRepository listingRepository;

    @Inject
    ListingMapper listingMapper;

    @Inject
    ListingFacetService listingFacetService;

    @ConfigProperty(name = "motoria.listing.default-currency", defaultValue = "CRC")
    String defaultCurrency;

    /**
     * One page of results: first the ids in order (native SQL with the filters), then the listings with their photos.
     */
    @Transactional
    public PageResponse<ListingSummaryResponse> search(ListingSearchRequest request) {
        ListingFilter filter = ListingSearchParser.parse(request, defaultCurrency);
        ListingSort sort = ListingSearchParser.sort(request.sort);
        int page = ListingSearchParser.page(request.page);
        int size = ListingSearchParser.size(request.size);
        List<UUID> ids = listingRepository.searchIds(filter, sort, page, size);
        List<ListingSummaryResponse> items = listingRepository.findByIds(ids).stream()
                .map(listingMapper::toSummary)
                .toList();
        long total = ids.isEmpty() && page == 0 ? 0 : listingRepository.countMatching(filter);
        return new PageResponse<>(items, page, size, total);
    }

    /**
     * The featured strip (add-promocion-redes): published listings featured now, in random order. It never changes the
     * order of {@link #search}.
     */
    @Transactional
    public List<ListingSummaryResponse> featured(int limit) {
        int safe = Math.min(Math.max(limit, 1), 12);
        return listingRepository.findByIds(listingRepository.featuredIds(Instant.now(), safe)).stream()
                .map(listingMapper::toSummary)
                .toList();
    }

    /**
     * Facets with the same filters as the search (sort and page are ignored).
     */
    public ListingFacetsResponse facets(ListingSearchRequest request) {
        ListingFilter filter = ListingSearchParser.parse(request, defaultCurrency);
        return listingFacetService.facets(filter);
    }
}
