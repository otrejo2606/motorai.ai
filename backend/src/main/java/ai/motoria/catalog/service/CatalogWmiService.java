package ai.motoria.catalog.service;

import ai.motoria.catalog.domain.CatalogWmi;
import ai.motoria.catalog.domain.VehicleCatalogCodes;
import ai.motoria.catalog.dto.CatalogViews;
import ai.motoria.catalog.mapper.CatalogViewMapper;
import ai.motoria.catalog.repository.CatalogMakeRepository;
import ai.motoria.catalog.repository.CatalogWmiRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;
import java.util.Optional;

/**
 * Reads the WMI of a VIN (positions 1 to 3, or 1 to 3 plus 12 to 14 for a low volume manufacturer) to suggest and check
 * the make (add-catalogo-vehiculos, design D6). Only a suggestion: a VIN that is unknown, invalid or inconsistent never
 * blocks a listing.
 */
@ApplicationScoped
public class CatalogWmiService {

    @Inject
    CatalogWmiRepository wmiRepository;

    @Inject
    CatalogMakeRepository makeRepository;

    /**
     * What the VIN says; {@code makeCode} (optional) is checked against the makes of its manufacturer.
     */
    public CatalogViews.VinSuggestionView suggest(String vin, String makeCode) {
        String normalized = VehicleCatalogCodes.normalizeVin(vin);
        String input = normalized != null ? normalized : (vin == null ? "" : vin.trim());
        Optional<CatalogWmi> wmi = findWmi(input);
        List<CatalogViews.MakeView> makes = wmi
                .map(found -> makeRepository.listByManufacturer(found.getManufacturerCode()).stream()
                        .map(CatalogViewMapper::make).toList())
                .orElse(List.of());
        Boolean consistent = null;
        if (makeCode != null && !makeCode.isBlank() && !makes.isEmpty()) {
            String wanted = makeCode.trim();
            consistent = makes.stream().anyMatch(make -> make.code().equals(wanted));
        }
        return new CatalogViews.VinSuggestionView(
                normalized != null ? normalized : input,
                normalized != null,
                VehicleCatalogCodes.checkDigitValid(normalized),
                VehicleCatalogCodes.region(input),
                wmi.map(CatalogWmi::getWmi).orElse(null),
                wmi.map(CatalogWmi::getManufacturerCode).orElse(null),
                wmi.map(CatalogWmi::getManufacturerName).orElse(null),
                wmi.map(CatalogWmi::getCountryName).orElse(null),
                wmi.map(CatalogWmi::getCountryCode).orElse(null),
                wmi.map(found -> found.getVehicleType().name()).orElse(null),
                makes,
                consistent);
    }

    /**
     * The only make the VIN points to; empty when the WMI is unknown or its manufacturer has several makes (the
     * matching then leaves it as a hint of the pending name).
     */
    public Optional<String> singleMake(String vin) {
        if (vin == null || vin.isBlank()) {
            return Optional.empty();
        }
        return findWmi(vin).flatMap(found -> {
            List<String> codes = makeRepository.listByManufacturer(found.getManufacturerCode()).stream()
                    .map(make -> make.getCode()).toList();
            return codes.size() == 1 ? Optional.of(codes.get(0)) : Optional.empty();
        });
    }

    private Optional<CatalogWmi> findWmi(String vinOrPrefix) {
        for (String candidate : VehicleCatalogCodes.wmiCandidates(vinOrPrefix)) {
            Optional<CatalogWmi> found = wmiRepository.findActive(candidate);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }
}
