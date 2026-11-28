package ai.motoria.listing.domain;

import java.util.List;

/**
 * Equipment block declared by the seller (add-caracteristicas-vehiculo): catalog toggles in catalog order, free extra
 * text, marchamo and RTV (null = not declared) and the technical sheet. It is replaced as a whole.
 */
public record DeclaredEquipment(
        List<VehicleFeature> features,
        String featuresExtra,
        Boolean taxPaid,
        Boolean inspectionCurrent,
        TechnicalSpecs specs) {

    public DeclaredEquipment {
        features = features == null ? List.of() : List.copyOf(features);
        specs = specs == null ? TechnicalSpecs.EMPTY : specs;
    }
}
