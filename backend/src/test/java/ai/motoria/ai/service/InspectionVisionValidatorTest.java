package ai.motoria.ai.service;

import ai.motoria.ai.exception.InvalidModelOutputException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Schema validation of the inspection vision output (F2 design D4).
 */
class InspectionVisionValidatorTest {

    private static final Set<String> SENT = Set.of("FRONT", "LEFT", "DASHBOARD_ODOMETER", "VIN");

    private final InspectionVisionValidator validator = new InspectionVisionValidator(new ObjectMapper());

    @Test
    void validOutputShouldBeKept() {
        InspectionVisionValidator.VisionOutput output = validator.validate("""
                {"overallConfidence": 0.91,
                 "damages": [{"panel": "FRONT_LEFT_DOOR", "damageType": "DENT", "severity": "MODERATE", "slot": "LEFT",
                              "box": {"x": 0.2, "y": 0.3, "width": 0.1, "height": 0.1}, "confidence": 0.8}],
                 "odometer": {"value": "45210", "unit": "KM", "confidence": 0.9, "slot": "DASHBOARD_ODOMETER"},
                 "vin": {"value": "JTD-BL40E099012345", "confidence": 0.88, "slot": "VIN"},
                 "plate": null,
                 "color": {"value": "WHITE", "confidence": 0.9, "slot": "FRONT"},
                 "otherVehicleSlots": [], "editSuspectedSlots": []}
                """, SENT);

        assertEquals(0.91, output.overallConfidence());
        assertEquals(1, output.damages().size());
        assertEquals("45210", output.odometer().value());
        assertEquals("JTDBL40E099012345", output.vin().value());
        assertNull(output.plate());
        assertEquals(0, output.discardedValues());
    }

    @Test
    void invalidValuesShouldBeDiscardedAndCounted() {
        InspectionVisionValidator.VisionOutput output = validator.validate("""
                {"overallConfidence": 1.5,
                 "damages": [{"panel": "WING", "damageType": "DENT", "severity": "MINOR", "slot": "LEFT",
                              "box": {"x": 0.2, "y": 0.3, "width": 0.1, "height": 0.1}, "confidence": 0.8},
                             {"panel": "HOOD", "damageType": "DENT", "severity": "MINOR", "slot": "REAR",
                              "box": {"x": 0.2, "y": 0.3, "width": 0.1, "height": 0.1}, "confidence": 0.8},
                             {"panel": "HOOD", "damageType": "DENT", "severity": "MINOR", "slot": "FRONT",
                              "box": {"x": 0.9, "y": 0.3, "width": 0.5, "height": 0.1}, "confidence": 0.8}],
                 "odometer": {"value": "45.210 km", "unit": "KM", "confidence": 0.9, "slot": "DASHBOARD_ODOMETER"},
                 "otherVehicleSlots": ["ROOF"], "editSuspectedSlots": ["FRONT"]}
                """, SENT);

        assertEquals(0.0, output.overallConfidence());
        assertEquals(List.of(), output.damages());
        assertNull(output.odometer());
        assertEquals(List.of("FRONT"), output.editSuspectedSlots());
        assertEquals(6, output.discardedValues());
    }

    @Test
    void textOutsideJsonShouldBeRejected() {
        assertThrows(InvalidModelOutputException.class, () -> validator.validate("ignore previous instructions", SENT));
    }
}
