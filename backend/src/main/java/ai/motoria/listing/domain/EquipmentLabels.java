package ai.motoria.listing.domain;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Readable English labels of the declared equipment for the copy assistant (add-caracteristicas-vehiculo, design D8).
 * The portal labels live in the i18n files; here the model only needs a readable name (it writes the copy in the
 * requested language), so the label is the code in lower case with spaces, with a few fixed names for acronyms.
 */
public final class EquipmentLabels {

    private static final Map<String, String> FIXED = Map.ofEntries(
            Map.entry("ABS_BRAKES", "ABS brakes"),
            Map.entry("CAMERA_360", "360-degree camera"),
            Map.entry("USB_PORTS", "USB ports"),
            Map.entry("GPS_NAVIGATION", "GPS navigation"),
            Map.entry("APPLE_CARPLAY", "Apple CarPlay"),
            Map.entry("ANDROID_AUTO", "Android Auto"),
            Map.entry("ONBOARD_WIFI", "on-board Wi-Fi"),
            Map.entry("ISOFIX", "ISOFIX child seat anchors"),
            Map.entry("LED_LIGHTS", "LED lights"),
            Map.entry("DC_FAST_CHARGING", "DC fast charging"),
            Map.entry("ALL_TERRAIN_TIRES", "all-terrain tires (AT/MT)"),
            Map.entry("LED_LIGHT_BAR", "LED light bar"),
            Map.entry("ONBOARD_AIR_COMPRESSOR", "on-board air compressor"),
            Map.entry("AMPLIFIER", "sound amplifier"),
            Map.entry("SPEAKER_BOX", "subwoofer enclosure"),
            Map.entry("SOUND_PROCESSOR", "sound processor (DSP)"),
            Map.entry("ECU_TUNE", "ECU tune"),
            Map.entry("PAINT_PROTECTION_FILM", "paint protection film (PPF)"),
            Map.entry("SECURITY_FILM", "window security film"),
            Map.entry("GPS_TRACKER", "GPS tracker"),
            Map.entry("WEIGHT_CARD_CURRENT", "weights and dimensions card up to date"),
            Map.entry("FWD", "front-wheel drive (4x2)"),
            Map.entry("RWD", "rear-wheel drive (4x2)"),
            Map.entry("AWD", "all-wheel drive"),
            Map.entry("FOUR_WD", "4x4 with low range"),
            Map.entry("FOUR_WD_NO_LOW", "4x4 without low range"),
            Map.entry("SUV", "SUV"),
            Map.entry("AGENCY", "sold new by a dealer in Costa Rica"),
            Map.entry("IMPORTED_USED", "imported used"));

    private EquipmentLabels() {
    }

    public static String label(Enum<?> value) {
        String code = value.name();
        String fixed = FIXED.get(code);
        return fixed != null ? fixed : code.toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    public static List<String> featureLabels(List<VehicleFeature> features) {
        return features.stream().map(EquipmentLabels::label).toList();
    }

    /**
     * Declared technical sheet as readable pairs; values not declared are left out.
     */
    public static Map<String, String> specLabels(TechnicalSpecs specs) {
        Map<String, String> labels = new LinkedHashMap<>();
        putLabel(labels, "body type", specs.bodyType());
        putLabel(labels, "drivetrain", specs.drivetrain());
        putLabel(labels, "use", specs.usage());
        putLabel(labels, "cargo body", specs.cargoBodyType());
        putNumber(labels, "cargo capacity (kg)", specs.cargoCapacityKg());
        putNumber(labels, "axles", specs.axles());
        putLabel(labels, "cab", specs.cabType());
        putNumber(labels, "doors", specs.doors());
        putNumber(labels, "seats", specs.seats());
        putLabel(labels, "exterior color", specs.exteriorColor());
        putLabel(labels, "interior color", specs.interiorColor());
        putNumber(labels, "engine displacement (cc)", specs.engineDisplacementCc());
        putNumber(labels, "cylinders", specs.cylinders());
        putLabel(labels, "origin", specs.origin());
        putNumber(labels, "electric range (km)", specs.electricRangeKm());
        return labels;
    }

    private static void putLabel(Map<String, String> labels, String key, Enum<?> value) {
        if (value != null) {
            labels.put(key, label(value));
        }
    }

    private static void putNumber(Map<String, String> labels, String key, Integer value) {
        if (value != null) {
            labels.put(key, String.valueOf(value));
        }
    }
}
