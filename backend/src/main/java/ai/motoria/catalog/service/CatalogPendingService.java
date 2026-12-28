package ai.motoria.catalog.service;

import ai.motoria.catalog.domain.CatalogEnums;
import ai.motoria.catalog.domain.CatalogMake;
import ai.motoria.catalog.domain.CatalogModel;
import ai.motoria.catalog.domain.CatalogPending;
import ai.motoria.catalog.domain.CatalogVersion;
import ai.motoria.catalog.domain.VehicleCatalogCodes;
import ai.motoria.catalog.dto.CatalogRequests;
import ai.motoria.catalog.dto.CatalogViews;
import ai.motoria.catalog.exception.CatalogErrorCodes;
import ai.motoria.catalog.mapper.CatalogViewMapper;
import ai.motoria.catalog.repository.CatalogMakeRepository;
import ai.motoria.catalog.repository.CatalogPendingListingRepository;
import ai.motoria.catalog.repository.CatalogPendingRepository;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.AuditSubject;
import io.quarkus.cache.CacheInvalidateAll;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Inbox of the names that did not match the catalog (add-catalogo-vehiculos, design D5): the ADMIN approves a name (it
 * becomes a new catalog entry), maps it to an existing code (an alias) or rejects it. Approved and mapped names are
 * aliases the matching reads, so the same text never comes back; the listings that carried it get the code when the
 * matching job or the next edit runs again.
 */
@ApplicationScoped
public class CatalogPendingService {

    @Inject
    CatalogAuditTrail auditTrail;

    static final int MAX_PAGE_SIZE = 100;

    @Inject
    CatalogPendingRepository pendingRepository;

    @Inject
    CatalogPendingListingRepository usageRepository;

    @Inject
    CatalogMakeRepository makeRepository;

    @Inject
    CatalogAdminService adminService;

    @Transactional
    public PageResponse<CatalogViews.PendingView> list(String status, int page, int size) {
        CatalogEnums.PendingStatus wanted = parseStatus(status);
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        PanacheQuery<CatalogPending> query = pendingRepository.page(wanted, safePage, safeSize);
        List<CatalogPending> items = query.list();
        Map<UUID, Long> counts = usageRepository.countByPending(items.stream().map(CatalogPending::getId).toList());
        List<CatalogViews.PendingView> views = items.stream()
                .map(pending -> CatalogViewMapper.pending(pending, counts.getOrDefault(pending.getId(), 0L)))
                .toList();
        return new PageResponse<>(views, safePage, safeSize, query.count());
    }

    /** Listings that carry the pending name (its usage). */
    @Transactional
    public List<UUID> listings(UUID id) {
        find(id);
        return usageRepository.listingsOf(id);
    }

    @Transactional
    @CacheInvalidateAll(cacheName = CatalogQueryService.MAKES_CACHE)
    @CacheInvalidateAll(cacheName = CatalogQueryService.MODELS_CACHE)
    @CacheInvalidateAll(cacheName = CatalogQueryService.VERSIONS_CACHE)
    public CatalogViews.PendingView decide(UUID id, CatalogRequests.DecidePending request) {
        // Row lock: two ADMIN deciding the same name at once must not overwrite each other's decision (ISO A.8.15).
        CatalogPending pending = pendingRepository.findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE)
                .orElseThrow(() -> notFound(id));
        if (pending.getStatus() != CatalogEnums.PendingStatus.PENDING) {
            throw new InvalidStateException(CatalogErrorCodes.CATALOG_PENDING_DECIDED,
                    "The pending name was already decided");
        }
        CatalogEnums.PendingStatus decision = parseStatus(request.decision());
        auditTrail.record("DECIDE_PENDING_" + decision.name(), pending.getProposedCode());
        String resolved = switch (decision) {
            case APPROVED -> approve(pending, request);
            case MAPPED -> map(pending, request.code());
            case REJECTED -> null;
            case PENDING -> throw decisionInvalid("A decision cannot be PENDING");
        };
        pending.decide(decision, resolved, AuditSubject.current(), Instant.now(), blankToNull(request.note()));
        long count = usageRepository.countByPending(List.of(pending.getId())).getOrDefault(pending.getId(), 0L);
        return CatalogViewMapper.pending(pending, count);
    }

    private String approve(CatalogPending pending, CatalogRequests.DecidePending request) {
        String name = blankToNull(request.name()) != null ? request.name().trim() : pending.getRawText();
        return switch (pending.getLevel()) {
            case MAKE -> {
                String code = VehicleCatalogCodes.makeCode(name);
                if (code == null || code.length() > 40 || name.length() > 80) {
                    throw decisionInvalid("The make name needs letters or digits, at most 80 characters");
                }
                if (makeRepository.findByIdOptional(code).isPresent()) {
                    throw new InvalidStateException(CatalogErrorCodes.CATALOG_CODE_TAKEN,
                            "The make already exists, map the name to it: " + code);
                }
                String type = blankToNull(request.vehicleType()) == null ? CatalogEnums.VehicleType.AUTOMOVIL.name()
                        : CatalogAdminService.vehicleType(request.vehicleType()).name();
                makeRepository.persist(CatalogMake.create(code, name, type));
                yield code;
            }
            case MODEL -> {
                CatalogMake make = adminService.findMake(pending.getParentCode());
                CatalogEnums.VehicleType type = blankToNull(request.vehicleType()) == null
                        ? CatalogEnums.VehicleType.AUTOMOVIL : CatalogAdminService.vehicleType(request.vehicleType());
                CatalogModel model = adminService.newModel(make.getCode(), name, type);
                yield model.getCode();
            }
            case VERSION -> {
                Integer year = request.yearFrom() != null ? request.yearFrom() : pending.getModelYear();
                CatalogVersionRules.Draft draft = CatalogVersionRules.normalize(new CatalogVersionRules.Draft(
                        pending.getParentCode(), name, year, null, null, null, null, null, null, null));
                List<CatalogVersionRules.Problem> problems = CatalogVersionRules.check(draft);
                if (!problems.isEmpty()) {
                    throw new InvalidRequestException(CatalogErrorCodes.CATALOG_DECISION_INVALID,
                            "The version is not valid",
                            problems.stream().map(problem -> problem.field() + ": " + problem.message()).toList());
                }
                adminService.findModel(pending.getParentCode());
                CatalogVersion version = adminService.newVersion(draft);
                yield version.getCode();
            }
        };
    }

    private String map(CatalogPending pending, String code) {
        String target = blankToNull(code);
        if (target == null) {
            throw decisionInvalid("MAPPED needs the code of an existing entry");
        }
        switch (pending.getLevel()) {
            case MAKE -> adminService.findMake(target);
            case MODEL -> {
                CatalogModel model = adminService.findModel(target);
                if (!model.getMakeCode().equals(pending.getParentCode())) {
                    throw decisionInvalid("The model belongs to another make: " + target);
                }
            }
            case VERSION -> {
                CatalogVersion version = adminService.findVersion(target);
                if (!version.getModelCode().equals(pending.getParentCode())) {
                    throw decisionInvalid("The version belongs to another model: " + target);
                }
            }
            default -> throw decisionInvalid("Unknown level");
        }
        return target;
    }

    private CatalogPending find(UUID id) {
        return pendingRepository.findByIdOptional(id).orElseThrow(() -> notFound(id));
    }

    private static NotFoundException notFound(UUID id) {
        return new NotFoundException(CatalogErrorCodes.CATALOG_PENDING_NOT_FOUND, "Pending name not found");
    }

    static CatalogEnums.PendingStatus parseStatus(String value) {
        if (value == null || value.isBlank()) {
            return CatalogEnums.PendingStatus.PENDING;
        }
        try {
            return CatalogEnums.PendingStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw decisionInvalid("Unknown status: " + value);
        }
    }

    private static InvalidRequestException decisionInvalid(String message) {
        return new InvalidRequestException(CatalogErrorCodes.CATALOG_DECISION_INVALID, message);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
