package ai.motoria.ai.service;

import ai.motoria.ai.exception.InvalidModelOutputException;
import ai.motoria.common.port.VisionDamage;
import ai.motoria.common.port.VisionReading;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validates the inspection vision output against the expected schema (F2 design D4): catalog codes only, slots among
 * the photos sent, boxes inside the photo, confidences in [0, 1], bounded lengths. Invalid values are discarded and
 * counted; output that is not a JSON object is rejected entirely.
 */
@ApplicationScoped
public class InspectionVisionValidator {

    static final Set<String> PANELS = Set.of(
            "FRONT_BUMPER", "REAR_BUMPER", "HOOD", "ROOF", "TRUNK_LID", "GRILLE", "WINDSHIELD", "REAR_WINDOW",
            "SIDE_WINDOW", "FRONT_LEFT_FENDER", "FRONT_RIGHT_FENDER", "FRONT_LEFT_DOOR", "FRONT_RIGHT_DOOR",
            "REAR_LEFT_DOOR", "REAR_RIGHT_DOOR", "REAR_LEFT_QUARTER", "REAR_RIGHT_QUARTER", "LEFT_ROCKER",
            "RIGHT_ROCKER", "LEFT_HEADLIGHT", "RIGHT_HEADLIGHT", "LEFT_TAILLIGHT", "RIGHT_TAILLIGHT", "LEFT_MIRROR",
            "RIGHT_MIRROR", "WHEEL_TIRE", "INTERIOR", "ENGINE_BAY", "UNDERBODY", "OTHER");
    static final Set<String> DAMAGE_TYPES = Set.of(
            "SCRATCH", "DENT", "CRACK", "CORROSION", "NON_ORIGINAL_PAINT", "PANEL_MISALIGNMENT");
    static final Set<String> SEVERITIES = Set.of("MINOR", "MODERATE", "SEVERE", "STRUCTURAL");
    static final Set<String> COLORS = Set.of(
            "WHITE", "BLACK", "GRAY", "SILVER", "RED", "BLUE", "GREEN", "YELLOW", "ORANGE", "BROWN", "BEIGE", "GOLD",
            "PURPLE", "OTHER");
    static final int MAX_DAMAGES = 60;
    private static final Pattern DIGITS = Pattern.compile("[0-9]{1,7}");
    private static final Pattern ALPHANUMERIC = Pattern.compile("[A-Z0-9]{2,20}");
    private static final Pattern VIN = Pattern.compile("[A-Z0-9]{5,20}");

    private final ObjectMapper objectMapper;

    @Inject
    public InspectionVisionValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public VisionOutput validate(String modelOutput, Set<String> sentSlots) {
        JsonNode root;
        try {
            root = objectMapper.readTree(modelOutput == null ? "" : modelOutput.trim());
        } catch (JsonProcessingException exception) {
            throw new InvalidModelOutputException("The model output is not valid JSON", exception);
        }
        if (root == null || !root.isObject()) {
            throw new InvalidModelOutputException("The model output is not a JSON object");
        }

        int[] discarded = {0};
        Double overall = readConfidence(root.get("overallConfidence"));
        if (overall == null) {
            discarded[0]++;
        }

        List<VisionDamage> damages = new ArrayList<>();
        JsonNode damageNodes = root.get("damages");
        if (damageNodes != null && damageNodes.isArray()) {
            for (JsonNode node : damageNodes) {
                VisionDamage damage = readDamage(node, sentSlots);
                if (damage == null || damages.size() >= MAX_DAMAGES) {
                    discarded[0]++;
                } else {
                    damages.add(damage);
                }
            }
        }

        VisionReading odometer = readOdometer(root.get("odometer"), sentSlots, discarded);
        VisionReading vin = readText(root.get("vin"), sentSlots, VIN, discarded);
        VisionReading plate = readText(root.get("plate"), sentSlots, ALPHANUMERIC, discarded);
        VisionReading color = readColor(root.get("color"), sentSlots, discarded);

        return new VisionOutput(
                overall == null ? 0.0 : overall,
                damages,
                odometer,
                vin,
                plate,
                color,
                readSlots(root.get("otherVehicleSlots"), sentSlots, discarded),
                readSlots(root.get("editSuspectedSlots"), sentSlots, discarded),
                discarded[0]);
    }

    private VisionDamage readDamage(JsonNode node, Set<String> sentSlots) {
        if (node == null || !node.isObject()) {
            return null;
        }
        String panel = upper(node.path("panel").asText(""));
        String type = upper(node.path("damageType").asText(""));
        String severity = upper(node.path("severity").asText(""));
        String slot = upper(node.path("slot").asText(""));
        Double confidence = readConfidence(node.get("confidence"));
        if (!PANELS.contains(panel) || !DAMAGE_TYPES.contains(type) || !SEVERITIES.contains(severity)
                || !sentSlots.contains(slot) || confidence == null) {
            return null;
        }
        JsonNode box = node.get("box");
        if (box == null || !box.isObject()) {
            return null;
        }
        Double x = readFraction(box.get("x"));
        Double y = readFraction(box.get("y"));
        Double width = readFraction(box.get("width"));
        Double height = readFraction(box.get("height"));
        if (x == null || y == null || width == null || height == null || width <= 0.0 || height <= 0.0
                || x + width > 1.0001 || y + height > 1.0001) {
            return null;
        }
        return new VisionDamage(panel, type, severity, slot, x, y, width, height, confidence);
    }

    private VisionReading readOdometer(JsonNode node, Set<String> sentSlots, int[] discarded) {
        if (node == null || node.isNull()) {
            return null;
        }
        String value = node.path("value").isValueNode() ? node.path("value").asText("").trim() : "";
        String unit = upper(node.path("unit").asText("KM"));
        String slot = upper(node.path("slot").asText(""));
        Double confidence = readConfidence(node.get("confidence"));
        if (!DIGITS.matcher(value).matches() || !("KM".equals(unit) || "MI".equals(unit))
                || !sentSlots.contains(slot) || confidence == null) {
            discarded[0]++;
            return null;
        }
        return new VisionReading(value, unit, confidence, slot);
    }

    private VisionReading readText(JsonNode node, Set<String> sentSlots, Pattern pattern, int[] discarded) {
        if (node == null || node.isNull()) {
            return null;
        }
        String value = node.path("value").isValueNode() ? normalize(node.path("value").asText("")) : "";
        String slot = upper(node.path("slot").asText(""));
        Double confidence = readConfidence(node.get("confidence"));
        if (!pattern.matcher(value).matches() || !sentSlots.contains(slot) || confidence == null) {
            discarded[0]++;
            return null;
        }
        return new VisionReading(value, null, confidence, slot);
    }

    private VisionReading readColor(JsonNode node, Set<String> sentSlots, int[] discarded) {
        if (node == null || node.isNull()) {
            return null;
        }
        String value = upper(node.path("value").asText(""));
        String slot = upper(node.path("slot").asText(""));
        Double confidence = readConfidence(node.get("confidence"));
        if (!COLORS.contains(value) || !sentSlots.contains(slot) || confidence == null) {
            discarded[0]++;
            return null;
        }
        return new VisionReading(value, null, confidence, slot);
    }

    private List<String> readSlots(JsonNode node, Set<String> sentSlots, int[] discarded) {
        Set<String> slots = new LinkedHashSet<>();
        if (node != null && node.isArray()) {
            for (JsonNode item : node) {
                String slot = upper(item.asText(""));
                if (sentSlots.contains(slot)) {
                    slots.add(slot);
                } else {
                    discarded[0]++;
                }
            }
        }
        return List.copyOf(slots);
    }

    private Double readConfidence(JsonNode node) {
        if (node == null || !node.isNumber()) {
            return null;
        }
        double value = node.asDouble();
        return value >= 0.0 && value <= 1.0 ? value : null;
    }

    private Double readFraction(JsonNode node) {
        return readConfidence(node);
    }

    private static String upper(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    /**
     * Upper case, letters and digits only (VIN and plate are compared without spaces or dashes).
     */
    static String normalize(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (char character : value.toUpperCase(Locale.ROOT).toCharArray()) {
            if ((character >= 'A' && character <= 'Z') || (character >= '0' && character <= '9')) {
                builder.append(character);
            }
        }
        return builder.toString();
    }

    /**
     * Validated output.
     */
    public record VisionOutput(
            double overallConfidence,
            List<VisionDamage> damages,
            VisionReading odometer,
            VisionReading vin,
            VisionReading plate,
            VisionReading color,
            List<String> otherVehicleSlots,
            List<String> editSuspectedSlots,
            int discardedValues) {
    }
}
