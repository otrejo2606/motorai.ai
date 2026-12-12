package ai.motoria.catalog.service;

import ai.motoria.catalog.domain.CatalogEnums;
import ai.motoria.catalog.domain.CatalogMake;
import ai.motoria.catalog.domain.CatalogModel;
import ai.motoria.catalog.domain.CatalogPending;
import ai.motoria.catalog.domain.CatalogVersion;
import ai.motoria.catalog.domain.VehicleCatalogCodes;
import ai.motoria.catalog.dto.CatalogViews;
import ai.motoria.catalog.exception.CatalogErrorCodes;
import ai.motoria.catalog.repository.CatalogMakeRepository;
import ai.motoria.catalog.repository.CatalogModelRepository;
import ai.motoria.catalog.repository.CatalogPendingRepository;
import ai.motoria.catalog.repository.CatalogVersionRepository;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.CatalogEntry;
import ai.motoria.common.port.CatalogMatch;
import ai.motoria.common.port.CatalogMatchRequest;
import ai.motoria.common.port.CatalogPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Adapter of {@link CatalogPort} (add-catalogo-vehiculos, design D4 and D5). Matching works level by level with the
 * codes of {@link VehicleCatalogCodes}: the make text gives a make code, the model text a model code inside that make,
 * the version text (style of the registry) a version of that model sold in the year. A level that is not in the
 * catalog is looked up among the names an ADMIN already approved or mapped (aliases); otherwise it is recorded as
 * pending with the listing as its usage, and the levels below it are not matched. Nothing here ever throws for an
 * unknown name.
 */
@ApplicationScoped
public class CatalogMatcher implements CatalogPort {

    @Inject
    CatalogMakeRepository makeRepository;

    @Inject
    CatalogModelRepository modelRepository;

    @Inject
    CatalogVersionRepository versionRepository;

    @Inject
    CatalogPendingRepository pendingRepository;

    @Inject
    CatalogPendingRecorder pendingRecorder;

    @Inject
    CatalogWmiService wmiService;

    @Inject
    CatalogQueryService queryService;

    @Override
    public CatalogMatch match(CatalogMatchRequest request) {
        CatalogEnums.PendingOrigin origin = CatalogMatchRequest.SELLER.equals(request.origin())
                ? CatalogEnums.PendingOrigin.SELLER : CatalogEnums.PendingOrigin.REGISTRY;
        String makeSlug = VehicleCatalogCodes.makeCode(request.makeText());
        if (makeSlug == null) {
            return CatalogMatch.NONE;
        }
        String makeCode = resolveMake(makeSlug).orElse(null);
        if (makeCode == null) {
            String suggested = wmiService.singleMake(request.vin()).orElse(null);
            pendingRecorder.record(CatalogEnums.PendingLevel.MAKE, makeSlug, null, request.makeText(),
                    request.modelYear(), origin, suggested, request.listingId());
            return CatalogMatch.NONE;
        }
        String modelSlug = VehicleCatalogCodes.modelCode(makeCode, request.modelText());
        if (modelSlug == null) {
            return new CatalogMatch(makeCode, null, null);
        }
        String modelCode = resolveModel(makeCode, modelSlug).orElse(null);
        if (modelCode == null) {
            pendingRecorder.record(CatalogEnums.PendingLevel.MODEL, modelSlug, makeCode, request.modelText(),
                    request.modelYear(), origin, null, request.listingId());
            return new CatalogMatch(makeCode, null, null);
        }
        String versionSlug = VehicleCatalogCodes.slug(request.versionText());
        if (versionSlug == null) {
            return new CatalogMatch(makeCode, modelCode, null);
        }
        String versionCode = resolveVersion(modelCode, versionSlug, request.modelYear()).orElse(null);
        if (versionCode == null) {
            pendingRecorder.record(CatalogEnums.PendingLevel.VERSION,
                    proposedVersionCode(modelCode, versionSlug, request.modelYear()), modelCode,
                    request.versionText(), request.modelYear(), origin, null, request.listingId());
        }
        return new CatalogMatch(makeCode, modelCode, versionCode);
    }

    @Override
    public CatalogMatch checkSelection(String makeCode, String modelCode, String versionCode, Integer modelYear) {
        String make = blankToNull(makeCode);
        String model = blankToNull(modelCode);
        String version = blankToNull(versionCode);
        if (make == null) {
            if (model != null || version != null) {
                throw invalidSelection("A model or version needs its make");
            }
            return CatalogMatch.NONE;
        }
        CatalogMake foundMake = makeRepository.findByIdOptional(make).filter(CatalogMake::isActive)
                .orElseThrow(() -> invalidSelection("Unknown or inactive make: " + make));
        if (model == null) {
            if (version != null) {
                throw invalidSelection("A version needs its model");
            }
            return new CatalogMatch(foundMake.getCode(), null, null);
        }
        CatalogModel foundModel = modelRepository.findByIdOptional(model).filter(CatalogModel::isActive)
                .filter(candidate -> candidate.getMakeCode().equals(foundMake.getCode()))
                .orElseThrow(() -> invalidSelection("Unknown or inactive model of the make: " + model));
        if (version == null) {
            return new CatalogMatch(foundMake.getCode(), foundModel.getCode(), null);
        }
        CatalogVersion foundVersion = versionRepository.findByIdOptional(version).filter(CatalogVersion::isActive)
                .filter(candidate -> candidate.getModelCode().equals(foundModel.getCode()))
                .filter(candidate -> candidate.coversYear(modelYear))
                .orElseThrow(() -> invalidSelection("Unknown or inactive version of the model and year: " + version));
        return new CatalogMatch(foundMake.getCode(), foundModel.getCode(), foundVersion.getCode());
    }

    @Override
    public List<CatalogEntry> describe(Collection<String> codes) {
        Set<String> makes = new LinkedHashSet<>();
        Set<String> models = new LinkedHashSet<>();
        Set<String> versions = new LinkedHashSet<>();
        for (String code : codes) {
            if (code == null || code.isBlank()) {
                continue;
            }
            long dots = code.chars().filter(character -> character == '.').count();
            if (dots == 0) {
                makes.add(code);
            } else if (dots == 1) {
                models.add(code);
            } else {
                versions.add(code);
            }
        }
        List<CatalogEntry> entries = new ArrayList<>();
        makeRepository.listByCodes(makes)
                .forEach(make -> entries.add(CatalogEntry.of(make.getCode(), make.getName(), null)));
        modelRepository.listByCodes(models)
                .forEach(model -> entries.add(CatalogEntry.of(model.getCode(), model.getName(), model.getMakeCode())));
        versionRepository.listByCodes(versions).forEach(version -> entries.add(new CatalogEntry(version.getCode(),
                version.getName(), version.getModelCode(), version.getYearFrom(), version.getYearTo())));
        return entries;
    }

    @Override
    public List<CatalogEntry> activeMakes() {
        return queryService.activeMakes().stream()
                .map(make -> CatalogEntry.of(make.code(), make.name(), null)).toList();
    }

    @Override
    public List<CatalogEntry> activeModels(Collection<String> makeCodes) {
        List<CatalogEntry> entries = new ArrayList<>();
        for (String makeCode : new LinkedHashSet<>(makeCodes)) {
            for (CatalogViews.ModelView model : queryService.activeModels(makeCode)) {
                entries.add(CatalogEntry.of(model.code(), model.name(), model.makeCode()));
            }
        }
        return entries;
    }

    @Override
    public List<CatalogEntry> activeVersions(Collection<String> modelCodes) {
        List<CatalogEntry> entries = new ArrayList<>();
        for (String modelCode : new LinkedHashSet<>(modelCodes)) {
            for (CatalogViews.VersionView version : queryService.activeVersions(modelCode)) {
                entries.add(new CatalogEntry(version.code(), version.name(), version.modelCode(), version.yearFrom(),
                        version.yearTo()));
            }
        }
        return entries;
    }

    Optional<String> resolveMake(String makeSlug) {
        Optional<CatalogMake> make = makeRepository.findByIdOptional(makeSlug).filter(CatalogMake::isActive);
        if (make.isPresent()) {
            return Optional.of(make.get().getCode());
        }
        return alias(CatalogEnums.PendingLevel.MAKE, makeSlug)
                .filter(code -> makeRepository.findByIdOptional(code).filter(CatalogMake::isActive).isPresent());
    }

    Optional<String> resolveModel(String makeCode, String modelSlug) {
        Optional<CatalogModel> model = modelRepository.findByIdOptional(modelSlug).filter(CatalogModel::isActive);
        if (model.isPresent()) {
            return Optional.of(model.get().getCode());
        }
        return alias(CatalogEnums.PendingLevel.MODEL, modelSlug)
                .filter(code -> modelRepository.findByIdOptional(code).filter(CatalogModel::isActive)
                        .filter(found -> found.getMakeCode().equals(makeCode)).isPresent());
    }

    Optional<String> resolveVersion(String modelCode, String versionSlug, Integer modelYear) {
        for (CatalogVersion version : versionRepository.listByModel(modelCode, true)) {
            if (versionSlug.equals(VehicleCatalogCodes.slug(version.getName())) && version.coversYear(modelYear)) {
                return Optional.of(version.getCode());
            }
        }
        return alias(CatalogEnums.PendingLevel.VERSION, proposedVersionCode(modelCode, versionSlug, modelYear))
                .filter(code -> versionRepository.findByIdOptional(code).filter(CatalogVersion::isActive)
                        .filter(found -> found.getModelCode().equals(modelCode)).isPresent());
    }

    private Optional<String> alias(CatalogEnums.PendingLevel level, String proposedCode) {
        return pendingRepository.findByCode(level, proposedCode).filter(CatalogPending::isAlias)
                .map(CatalogPending::getResolvedCode);
    }

    /**
     * Code a pending version is kept under: the version code of the year of the vehicle, or {@code <model>.<version>}
     * when the year is unknown (it is only a key of the inbox, never a catalog code).
     */
    static String proposedVersionCode(String modelCode, String versionSlug, Integer modelYear) {
        if (modelYear == null) {
            return modelCode + "." + versionSlug;
        }
        return modelCode + "." + modelYear + "." + versionSlug;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static InvalidRequestException invalidSelection(String message) {
        return new InvalidRequestException(CatalogErrorCodes.CATALOG_SELECTION_INVALID, message);
    }
}
