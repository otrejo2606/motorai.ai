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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Reference prices loaded by an ADMIN for the cold start (add-comparador-precio, design D3). A loaded value is never
 * edited: it is retired and a new one is loaded, so the audit columns keep who loaded and who retired each value.
 * Loading or retiring empties the {@code fair-price} cache so the next estimate uses the change.
 */
@ApplicationScoped
public class ReferencePriceService {

    static final int MAX_PAGE_SIZE = 100;
    /** Problem of an import row whose catalog codes do not check (CATALOG_SELECTION_INVALID). */
    static final String CATALOG_PROBLEM = "catalogSelection";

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
        List<String> problems = problems(request);
        if (!problems.isEmpty()) {
            throw new InvalidRequestException(AiErrorCodes.REFERENCE_PRICE_INVALID, "The reference price is not valid",
                    problems);
        }
        // A catalog check failure is thrown as is (HTTP 400 CATALOG_SELECTION_INVALID).
        ReferencePrice reference = build(request);
        referencePriceRepository.persist(reference);
        return PricingViewMapper.referencePrice(reference);
    }

    /**
     * Bulk load of reference prices (CSV import of the backoffice), all rows or none in one transaction. Every row is
     * checked with the rules of {@link #create(PricingRequests.CreateReferencePrice)}; a catalog check failure is
     * reported as a problem of its row ({@code catalogSelection}) instead of ending the load. With any problem nothing
     * is retired nor loaded: HTTP 400 REFERENCE_PRICE_IMPORT_INVALID with one detail per problem, {@code "row N:
     * problem"}, N counted from 1 within the request.
     * <p>
     * When {@code replaceSource} is not blank, the active references whose declared source is exactly that name (trimmed)
     * are retired first, in each country of the rows: this is how a monthly refresh replaces the previous load of the
     * same source. The backoffice sends a large file in sequential requests of up to 1000 rows and gives
     * {@code replaceSource} only with the first one, so each request is its own transaction: when a later request fails
     * the earlier ones stay loaded, and loading the whole file again with replacement leaves exactly one copy.
     */
    @Transactional
    @CacheInvalidateAll(cacheName = "fair-price")
    public PricingViews.ImportResult importAll(PricingRequests.ImportReferencePrices request) {
        List<PricingRequests.CreateReferencePrice> rows = request.rows();
        List<ReferencePrice> references = new ArrayList<>(rows.size());
        List<PricingViews.RowError> errors = new ArrayList<>();
        for (int index = 0; index < rows.size(); index++) {
            PricingRequests.CreateReferencePrice row = rows.get(index);
            int number = index + 1;
            List<String> problems = problems(row);
            if (!problems.isEmpty()) {
                errors.add(new PricingViews.RowError(number, AiErrorCodes.REFERENCE_PRICE_INVALID, problems));
                continue;
            }
            try {
                references.add(build(row));
            } catch (InvalidRequestException exception) {
                errors.add(new PricingViews.RowError(number, exception.getCode(), List.of(CATALOG_PROBLEM)));
            }
        }
        if (!errors.isEmpty()) {
            List<String> details = new ArrayList<>();
            for (PricingViews.RowError error : errors) {
                for (String problem : error.problems()) {
                    details.add("row " + error.row() + ": " + problem);
                }
            }
            throw new InvalidRequestException(AiErrorCodes.REFERENCE_PRICE_IMPORT_INVALID,
                    "The reference price import has invalid rows", details);
        }
        int deactivated = 0;
        String source = blankToNull(request.replaceSource());
        if (source != null) {
            String by = AuditSubject.current();
            Instant at = Instant.now();
            Set<String> countries = new LinkedHashSet<>();
            references.forEach(reference -> countries.add(reference.getCountryCode()));
            for (String country : countries) {
                for (ReferencePrice previous : referencePriceRepository.listActiveBySource(country, source)) {
                    previous.deactivate(by, at);
                    deactivated++;
                }
            }
        }
        referencePriceRepository.persist(references);
        return new PricingViews.ImportResult(references.size(), deactivated, List.of());
    }

    /** Rules of a reference price beyond the bean validation of its fields: problem codes, empty when valid. */
    private static List<String> problems(PricingRequests.CreateReferencePrice request) {
        List<String> problems = new ArrayList<>();
        if ((request.mileageMin() == null) != (request.mileageMax() == null)) {
            problems.add("mileageRange");
        } else if (request.mileageMin() != null && request.mileageMax() < request.mileageMin()) {
            problems.add("mileageRange");
        }
        if (request.validUntil().isBefore(request.validFrom())) {
            problems.add("validity");
        }
        return problems;
    }

    /**
     * The reference of a request that passed {@link #problems(PricingRequests.CreateReferencePrice)}, not persisted.
     *
     * @throws InvalidRequestException CATALOG_SELECTION_INVALID when the catalog codes do not check
     */
    private ReferencePrice build(PricingRequests.CreateReferencePrice request) {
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
        return reference;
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
