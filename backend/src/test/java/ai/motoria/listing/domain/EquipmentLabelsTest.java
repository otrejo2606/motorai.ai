package ai.motoria.listing.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EquipmentLabelsTest {

    @Test
    void featureLabelsShouldBeReadable() {
        assertEquals(List.of("air conditioning", "ABS brakes", "360-degree camera"),
                EquipmentLabels.featureLabels(List.of(VehicleFeature.AIR_CONDITIONING, VehicleFeature.ABS_BRAKES,
                        VehicleFeature.CAMERA_360)));
    }

    @Test
    void accessoryLabelsShouldBeReadable() {
        assertEquals(List.of("snorkel", "sound amplifier", "subwoofer", "LED light bar"),
                EquipmentLabels.featureLabels(List.of(VehicleFeature.SNORKEL, VehicleFeature.AMPLIFIER,
                        VehicleFeature.SUBWOOFER, VehicleFeature.LED_LIGHT_BAR)));
    }

    @Test
    void theFeaturesAddedForTheSearchShouldHaveReadableLabels() {
        assertEquals(List.of("rear defroster", "trip computer", "hill descent control",
                        "weights and dimensions card up to date"),
                EquipmentLabels.featureLabels(List.of(VehicleFeature.REAR_DEFROSTER, VehicleFeature.TRIP_COMPUTER,
                        VehicleFeature.HILL_DESCENT_CONTROL, VehicleFeature.WEIGHT_CARD_CURRENT)));
    }

    @Test
    void everyFeatureShouldHaveALabelWithoutUnderscores() {
        for (VehicleFeature feature : VehicleFeature.values()) {
            String label = EquipmentLabels.label(feature);
            assertFalse(label.isBlank(), feature.name());
            assertFalse(label.contains("_"), feature.name());
        }
    }

    @Test
    void specLabelsShouldLeaveOutWhatWasNotDeclared() {
        TechnicalSpecs specs = new TechnicalSpecs(BodyType.PICKUP, Drivetrain.FOUR_WD, null, null, 1000, null, null,
                4, null, VehicleColor.LIGHT_BLUE, null, null, null, VehicleOrigin.AGENCY, null);

        Map<String, String> labels = EquipmentLabels.specLabels(specs);

        assertEquals("pickup", labels.get("body type"));
        assertEquals("4x4 with low range", labels.get("drivetrain"));
        assertEquals("1000", labels.get("cargo capacity (kg)"));
        assertEquals("4", labels.get("doors"));
        assertEquals("light blue", labels.get("exterior color"));
        assertEquals("sold new by a dealer in Costa Rica", labels.get("origin"));
        assertFalse(labels.containsKey("seats"));
        assertTrue(EquipmentLabels.specLabels(TechnicalSpecs.EMPTY).isEmpty());
    }
}
