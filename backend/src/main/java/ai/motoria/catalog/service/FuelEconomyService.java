package ai.motoria.catalog.service;

import ai.motoria.catalog.domain.FuelEconomy;
import ai.motoria.catalog.domain.FuelEconomyKeys;
import ai.motoria.catalog.domain.FuelEconomyMatcher;
import ai.motoria.catalog.domain.VehicleCatalogCodes;
import ai.motoria.catalog.repository.FuelEconomyRepository;
import ai.motoria.common.port.FuelEconomyPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Implementation of {@link FuelEconomyPort}: reads the variants of the model in a window of years and lets
 * {@link FuelEconomyMatcher} choose by levels. A listing matched to the catalog is looked up by its catalog model only
 * (never by a shorter name: «Corolla Cross» is not a «Corolla»); a free name also tries its shorter forms («Hilux SR5»
 * tries HILUX), and that answer is always approximate.
 */
@ApplicationScoped
public class FuelEconomyService implements FuelEconomyPort {

    @Inject
    FuelEconomyRepository repository;

    @Override
    @Transactional
    public Optional<FuelEconomyPort.Reference> find(Vehicle vehicle) {
        if (vehicle == null || vehicle.modelYear() == null) {
            return Optional.empty();
        }
        String makeCode;
        List<String> keys;
        String catalogModel = vehicle.catalogModelCode();
        if (catalogModel != null && catalogModel.indexOf('.') > 0) {
            makeCode = VehicleCatalogCodes.makeOf(catalogModel);
            String key = FuelEconomyKeys.modelKey(makeCode, catalogModel.substring(catalogModel.indexOf('.') + 1));
            keys = key == null ? List.of() : List.of(key);
        } else {
            makeCode = FuelEconomyKeys.makeCode(vehicle.brand());
            keys = FuelEconomyKeys.candidateKeys(vehicle.brand(), vehicle.model());
        }
        if (makeCode == null || keys.isEmpty()) {
            return Optional.empty();
        }
        int year = vehicle.modelYear();
        List<FuelEconomyMatcher.Row> rows = repository.candidates(makeCode, keys,
                        year - FuelEconomyMatcher.YEAR_WINDOW, year + FuelEconomyMatcher.YEAR_WINDOW).stream()
                .map(FuelEconomy::toRow).toList();
        FuelEconomyMatcher.Query query = new FuelEconomyMatcher.Query(keys, year, vehicle.displacementCc(),
                fuel(vehicle.fuel()), transmission(vehicle.transmission()), drive(vehicle.drivetrain()));
        return FuelEconomyMatcher.match(query, rows).map(match -> new FuelEconomyPort.Reference(
                match.level().name(), match.approximate(), match.referenceYear(), match.variants(), match.cityKml(),
                match.highwayKml(), match.combinedKml(), match.kwhPer100Km(), match.source(), match.sourceRef()));
    }

    /** Fuel of the listing to the list of the catalog; a value without figures (LPG conversion, OTHER) stays as is. */
    static String fuel(String listingFuel) {
        if (listingFuel == null) {
            return null;
        }
        return switch (listingFuel) {
            case "GASOLINE" -> "GASOLINA";
            case "DIESEL" -> "DIESEL";
            case "HYBRID" -> "HIBRIDO";
            case "PLUG_IN_HYBRID" -> "HIBRIDO_PHEV";
            case "ELECTRIC" -> "ELECTRICO";
            case "LPG" -> "GLP";
            default -> "OTRO";
        };
    }

    static String transmission(String listingTransmission) {
        if (listingTransmission == null) {
            return null;
        }
        return switch (listingTransmission) {
            case "MANUAL" -> "MANUAL";
            case "AUTOMATIC" -> "AUTOMATICA";
            case "CVT" -> "CVT";
            case "DUAL_CLUTCH" -> "DCT";
            default -> null;
        };
    }

    static String drive(String listingDrivetrain) {
        if (listingDrivetrain == null) {
            return null;
        }
        return switch (listingDrivetrain) {
            case "FWD" -> "FWD";
            case "RWD" -> "RWD";
            case "AWD" -> "AWD";
            case "FOUR_WD", "FOUR_WD_NO_LOW" -> "4X4";
            default -> null;
        };
    }
}
