package ai.motoria.catalog.service;

import ai.motoria.catalog.domain.CatalogEnums;
import ai.motoria.catalog.domain.CatalogMake;
import ai.motoria.catalog.domain.CatalogModel;
import ai.motoria.catalog.domain.CatalogVersion;
import ai.motoria.catalog.domain.VehicleCatalogCodes;
import ai.motoria.catalog.dto.CatalogRequests;
import ai.motoria.catalog.dto.CatalogViews;
import ai.motoria.catalog.exception.CatalogErrorCodes;
import ai.motoria.catalog.mapper.CatalogViewMapper;
import ai.motoria.catalog.repository.CatalogMakeRepository;
import ai.motoria.catalog.repository.CatalogModelRepository;
import ai.motoria.catalog.repository.CatalogVersionRepository;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import io.quarkus.cache.CacheInvalidateAll;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Maintenance of the catalog by an ADMIN (add-catalogo-vehiculos, design D7): create makes, models and versions, rename
 * them without changing their code, and deactivate or reactivate them. Nothing is deleted: the codes are shared with
 * OMNIA and NEXUS and stay valid in old listings. Every write empties the catalog caches.
 */
@ApplicationScoped
public class CatalogAdminService {

    @Inject
    CatalogAuditTrail auditTrail;

    @Inject
    CatalogMakeRepository makeRepository;

    @Inject
    CatalogModelRepository modelRepository;

    @Inject
    CatalogVersionRepository versionRepository;

    @Inject
    CatalogMakeLogoService logoService;

    @Transactional
    public List<CatalogViews.MakeView> listMakes(boolean activeOnly) {
        return makeRepository.listMakes(activeOnly).stream()
                .map(make -> CatalogViewMapper.make(make, logoService::publicUrl, true)).toList();
    }

    @Transactional
    public List<CatalogViews.ModelView> listModels(String makeCode, boolean activeOnly) {
        findMake(makeCode);
        return modelRepository.listByMake(makeCode, activeOnly).stream().map(CatalogViewMapper::model).toList();
    }

    @Transactional
    public List<CatalogViews.VersionView> listVersions(String modelCode, boolean activeOnly) {
        findModel(modelCode);
        return versionRepository.listByModel(modelCode, activeOnly).stream().map(CatalogViewMapper::version).toList();
    }

    @Transactional
    @CacheInvalidateAll(cacheName = CatalogQueryService.MAKES_CACHE)
    public CatalogViews.MakeView createMake(CatalogRequests.CreateMake request) {
        auditTrail.record("CREATE_MAKE", request.name());
        String code = VehicleCatalogCodes.makeCode(request.name());
        if (code == null || code.length() > 40) {
            throw invalid("The make name needs letters or digits and a code of at most 40 characters");
        }
        if (makeRepository.findByIdOptional(code).isPresent()) {
            throw taken(code);
        }
        CatalogMake make = CatalogMake.create(code, request.name().trim(), vehicleTypes(request.vehicleTypes()));
        makeRepository.persist(make);
        return CatalogViewMapper.make(make, logoService::publicUrl, true);
    }

    @Transactional
    @CacheInvalidateAll(cacheName = CatalogQueryService.MAKES_CACHE)
    public CatalogViews.MakeView renameMake(String code, CatalogRequests.Rename request) {
        auditTrail.record("RENAME_MAKE", code);
        CatalogMake make = findMake(code);
        if (request.name().trim().length() > 80) {
            throw invalid("The make name has at most 80 characters");
        }
        make.rename(request.name().trim());
        return CatalogViewMapper.make(make, logoService::publicUrl, true);
    }

    @Transactional
    @CacheInvalidateAll(cacheName = CatalogQueryService.MAKES_CACHE)
    public CatalogViews.MakeView setMakeActive(String code, CatalogRequests.SetActive request) {
        auditTrail.record(Boolean.TRUE.equals(request.active()) ? "ACTIVATE_MAKE" : "DEACTIVATE_MAKE", code);
        CatalogMake make = findMake(code);
        make.setActive(request.active());
        return CatalogViewMapper.make(make, logoService::publicUrl, true);
    }

    @Transactional
    @CacheInvalidateAll(cacheName = CatalogQueryService.MODELS_CACHE)
    public CatalogViews.ModelView createModel(CatalogRequests.CreateModel request) {
        auditTrail.record("CREATE_MODEL", request.makeCode() + "/" + request.name());
        CatalogMake make = findMake(request.makeCode().trim());
        CatalogEnums.VehicleType type = vehicleType(request.vehicleType());
        CatalogModel model = newModel(make.getCode(), request.name().trim(), type);
        return CatalogViewMapper.model(model);
    }

    /** Creates a model of an existing make (also used when an ADMIN approves a pending model). */
    CatalogModel newModel(String makeCode, String name, CatalogEnums.VehicleType type) {
        String code = VehicleCatalogCodes.modelCode(makeCode, name);
        if (code == null || code.length() > 120 || name.length() > 120) {
            throw invalid("The model name needs letters or digits and a code of at most 120 characters");
        }
        if (modelRepository.findByIdOptional(code).isPresent()) {
            throw taken(code);
        }
        CatalogModel model = CatalogModel.create(code, makeCode, name, type);
        modelRepository.persist(model);
        return model;
    }

    @Transactional
    @CacheInvalidateAll(cacheName = CatalogQueryService.MODELS_CACHE)
    public CatalogViews.ModelView renameModel(String code, CatalogRequests.Rename request) {
        auditTrail.record("RENAME_MODEL", code);
        CatalogModel model = findModel(code);
        model.rename(request.name().trim());
        return CatalogViewMapper.model(model);
    }

    @Transactional
    @CacheInvalidateAll(cacheName = CatalogQueryService.MODELS_CACHE)
    public CatalogViews.ModelView setModelActive(String code, CatalogRequests.SetActive request) {
        auditTrail.record(Boolean.TRUE.equals(request.active()) ? "ACTIVATE_MODEL" : "DEACTIVATE_MODEL", code);
        CatalogModel model = findModel(code);
        model.setActive(request.active());
        return CatalogViewMapper.model(model);
    }

    @Transactional
    @CacheInvalidateAll(cacheName = CatalogQueryService.VERSIONS_CACHE)
    public CatalogViews.VersionView createVersion(CatalogRequests.CreateVersion request) {
        auditTrail.record("CREATE_VERSION", request.modelCode() + "/" + request.name());
        CatalogVersionRules.Draft draft = CatalogVersionRules.normalize(new CatalogVersionRules.Draft(
                request.modelCode(), request.name(), request.yearFrom(), request.yearTo(), request.bodyType(),
                request.fuelType(), request.displacementCc(), request.driveType(), request.transmission(),
                request.doors()));
        List<CatalogVersionRules.Problem> problems = CatalogVersionRules.check(draft);
        if (!problems.isEmpty()) {
            throw new InvalidRequestException(CatalogErrorCodes.CATALOG_ENTRY_INVALID, "The version is not valid",
                    problems.stream().map(problem -> problem.field() + ": " + problem.message()).toList());
        }
        findModel(draft.modelCode());
        return CatalogViewMapper.version(newVersion(draft));
    }

    /** Creates a checked version (form, CSV import or approval of a pending version). */
    CatalogVersion newVersion(CatalogVersionRules.Draft draft) {
        String code = CatalogVersionRules.codeOf(draft);
        if (code == null || code.length() > 160) {
            throw invalid("The version code would be empty or longer than 160 characters");
        }
        if (versionRepository.findByIdOptional(code).isPresent()) {
            throw taken(code);
        }
        CatalogVersion version = CatalogVersion.create(code, draft.modelCode(), draft.name(), draft.yearFrom(),
                draft.yearTo(), draft.bodyType(), draft.fuelType(), draft.displacementCc(), draft.driveType(),
                draft.transmission(), draft.doors());
        versionRepository.persist(version);
        return version;
    }

    @Transactional
    @CacheInvalidateAll(cacheName = CatalogQueryService.VERSIONS_CACHE)
    public CatalogViews.VersionView renameVersion(String code, CatalogRequests.Rename request) {
        auditTrail.record("RENAME_VERSION", code);
        CatalogVersion version = findVersion(code);
        version.rename(request.name().trim());
        return CatalogViewMapper.version(version);
    }

    @Transactional
    @CacheInvalidateAll(cacheName = CatalogQueryService.VERSIONS_CACHE)
    public CatalogViews.VersionView setVersionActive(String code, CatalogRequests.SetActive request) {
        auditTrail.record(Boolean.TRUE.equals(request.active()) ? "ACTIVATE_VERSION" : "DEACTIVATE_VERSION", code);
        CatalogVersion version = findVersion(code);
        version.setActive(request.active());
        return CatalogViewMapper.version(version);
    }

    CatalogMake findMake(String code) {
        return makeRepository.findByIdOptional(code).orElseThrow(() -> new NotFoundException(
                CatalogErrorCodes.CATALOG_MAKE_NOT_FOUND, "Make not found: " + code));
    }

    CatalogModel findModel(String code) {
        return modelRepository.findByIdOptional(code).orElseThrow(() -> new NotFoundException(
                CatalogErrorCodes.CATALOG_MODEL_NOT_FOUND, "Model not found: " + code));
    }

    CatalogVersion findVersion(String code) {
        return versionRepository.findByIdOptional(code).orElseThrow(() -> new NotFoundException(
                CatalogErrorCodes.CATALOG_VERSION_NOT_FOUND, "Version not found: " + code));
    }

    /** Canonical vehicle types joined by commas, in the order of the enumeration, as catalog.make stores them. */
    static String vehicleTypes(List<String> requested) {
        Set<CatalogEnums.VehicleType> types = new LinkedHashSet<>();
        List<String> unknown = new ArrayList<>();
        for (String value : requested == null ? List.<String>of() : requested) {
            try {
                types.add(vehicleType(value));
            } catch (InvalidRequestException exception) {
                unknown.add(String.valueOf(value));
            }
        }
        if (types.isEmpty() || !unknown.isEmpty()) {
            throw new InvalidRequestException(CatalogErrorCodes.CATALOG_ENTRY_INVALID,
                    "Unknown or missing vehicle types", unknown);
        }
        List<String> ordered = new ArrayList<>();
        for (CatalogEnums.VehicleType type : CatalogEnums.VehicleType.values()) {
            if (types.contains(type)) {
                ordered.add(type.name());
            }
        }
        return String.join(",", ordered);
    }

    static CatalogEnums.VehicleType vehicleType(String value) {
        if (value == null || value.isBlank()) {
            throw invalid("A vehicle type is required");
        }
        try {
            return CatalogEnums.VehicleType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw invalid("Unknown vehicle type: " + value);
        }
    }

    static InvalidRequestException invalid(String message) {
        return new InvalidRequestException(CatalogErrorCodes.CATALOG_ENTRY_INVALID, message);
    }

    static InvalidStateException taken(String code) {
        return new InvalidStateException(CatalogErrorCodes.CATALOG_CODE_TAKEN, "The code already exists: " + code);
    }
}
