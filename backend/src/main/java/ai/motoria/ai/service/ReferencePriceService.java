package ai.motoria.ai.service;

import ai.motoria.ai.domain.ReferencePrice;
import ai.motoria.ai.dto.PricingRequests;
import ai.motoria.ai.dto.PricingViews;
import ai.motoria.ai.exception.AiErrorCodes;
import ai.motoria.ai.repository.ReferencePriceRepository;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.AuditSubject;
import ai.motoria.common.port.CatalogMatch;
import ai.motoria.common.port.CatalogPort;
import io.quarkus.cache.CacheInvalidateAll;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Reference prices loaded by an ADMIN for the cold start (add-comparador-precio, design D3). A loaded value is never
 * edited: it is retired and a new one is loaded, so the audit columns keep who loaded and who retired each value.
 * Loading or retiring empties the {@code fair-price} cache so the next estimate uses the change.
 */
@ApplicationScoped
public class ReferencePriceService {

    static final int MAX_PAGE_SIZE = 100;

    @Inject
    ReferencePriceRepository referencePriceRepository;

    @Inject
    PricingSettings settings;

    @Inject
    CatalogPort catalogPort;

    @Transactional
    public PageResponse<PricingViews.ReferencePriceView> list(String country, boolean activeOnly, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        PanacheQuery<ReferencePrice> query = referencePriceRepository.page(country(country), activeOnly, safePage,
                safeSize);
        List<PricingViews.ReferencePriceView> items = query.list().stream()
                .map(PricingViewMapper::referencePrice)
                .toList();
        return new PageResponse<>(items, safePage, safeSize, query.count());
    }

    @Transactional
    @CacheInvalidateAll(cacheName = "fair-price")
    public PricingViews.ReferencePriceView create(PricingRequests.CreateReferencePrice request) {
        List<String> problems = new ArrayList<>();
        if ((request.mileageMin() == null) != (request.mileageMax() == null)) {
            problems.add("mileageRange");
        } else if (request.mileageMin() != null && request.mileageMax() < request.mileageMin()) {
            problems.add("mileageRange");
        }
        if (request.validUntil().isBefore(request.validFrom())) {
            problems.add("validity");
        }
        if (!problems.isEmpty()) {
            throw new InvalidRequestException(AiErrorCodes.REFERENCE_PRICE_INVALID, "The reference price is not valid",
                    problems);
        }
        ReferencePrice reference = ReferencePrice.load(country(request.countryCode()), request.brand().trim(),
                request.model().trim(), request.modelYear(), blankToNull(request.versionLabel()),
                request.mileageMin(), request.mileageMax(), request.price(), request.currency(),
                request.sourceName().trim(), request.sourceDate(), request.validFrom(), request.validUntil(),
                blankToNull(request.notes()));
        String modelCode = blankToNull(request.catalogModelCode());
        String versionCode = blankToNull(request.catalogVersionCode());
        if (modelCode != null || versionCode != null) {
            // add-catalogo-vehiculos (design D7): codes picked from the catalog, checked as a choice of the seller
            // (HTTP 400 CATALOG_SELECTION_INVALID when the model is missing, inactive or the version does not cover the
            // year).
            String makeCode = modelCode == null ? null : modelCode.substring(0, Math.max(modelCode.indexOf('.'), 0));
            CatalogMatch checked = catalogPort.checkSelection(blankToNull(makeCode), modelCode, versionCode,
                    request.modelYear());
            reference.withCatalog(checked.modelCode(), checked.versionCode());
        }
        referencePriceRepository.persist(reference);
        return PricingViewMapper.referencePrice(reference);
    }

    @Transactional
    @CacheInvalidateAll(cacheName = "fair-price")
    public PricingViews.ReferencePriceView deactivate(UUID id) {
        ReferencePrice reference = referencePriceRepository.findByIdOptional(id)
                .orElseThrow(() -> new NotFoundException(AiErrorCodes.REFERENCE_PRICE_NOT_FOUND,
                        "The reference price does not exist"));
        reference.deactivate(AuditSubject.current(), Instant.now());
        return PricingViewMapper.referencePrice(reference);
    }

    private String country(String requested) {
        return requested == null || requested.isBlank() ? settings.country() : requested;
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
