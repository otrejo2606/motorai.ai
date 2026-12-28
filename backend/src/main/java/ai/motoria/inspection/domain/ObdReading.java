package ai.motoria.inspection.domain;

import ai.motoria.common.port.ObdProtocol;
import ai.motoria.common.port.ObdReportReaderPort;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * What Motoria read in a scanner report (add-lectura-obd, design D2), by the rules or by the AI fallback. The AI answer
 * goes through the same format rules as the regex: a code that is not a valid OBD-II code (or OBD-I number, for an
 * OBD-I vehicle) is dropped, an unknown state becomes UNKNOWN, a VIN must have 17 valid characters.
 */
public record ObdReading(
        List<Code> codes,
        String vin,
        Integer odometerKm,
        boolean aiUsed,
        String aiError,
        UUID aiInferenceId) {

    private static final Pattern VIN = Pattern.compile("[A-HJ-NPR-Z0-9]{17}");

    public record Code(String code, String faultByte, ObdCodeStatus status, String scannerDescription,
                       ObdCodeOrigin origin) {
    }

    public static ObdReading ofRules(ObdReportParser.ParsedReport parsed) {
        List<Code> codes = parsed.codes().stream()
                .map(code -> new Code(code.code(), code.faultByte(), code.status(), code.reportDescription(),
                        ObdCodeOrigin.RULES))
                .toList();
        return new ObdReading(codes, parsed.vin(), parsed.odometerKm(), false, null, null);
    }

    /**
     * Validated AI answer, merged with what the rules found (the rules keep their codes; the VIN and the odometer of
     * the rules win).
     */
    public static ObdReading withAi(ObdReading rules, ObdReportReaderPort.ObdReading answer, ObdProtocol protocol) {
        if (answer == null || !answer.ok()) {
            return new ObdReading(rules.codes(), rules.vin(), rules.odometerKm(), true,
                    answer == null ? "AI_PROVIDER_ERROR" : answer.errorCode(),
                    answer == null ? null : answer.inferenceId());
        }
        Map<String, Code> merged = new LinkedHashMap<>();
        rules.codes().forEach(code -> merged.put(code.code(), code));
        for (ObdReportReaderPort.Code proposed : answer.codes()) {
            String code = validCode(proposed.code(), protocol);
            if (code == null || merged.containsKey(code) || merged.size() >= ObdReportParser.MAX_CODES) {
                continue;
            }
            merged.put(code, new Code(code, null, status(proposed.status()), proposed.scannerDescription(), ObdCodeOrigin.AI));
        }
        String vin = rules.vin();
        if (vin == null && answer.vin() != null) {
            String candidate = answer.vin().replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
            vin = VIN.matcher(candidate).matches() ? candidate : null;
        }
        Integer km = rules.odometerKm();
        if (km == null && answer.odometerKm() != null && answer.odometerKm() > 0 && answer.odometerKm() <= ObdReportParser.MAX_KM) {
            km = answer.odometerKm();
        }
        return new ObdReading(new ArrayList<>(merged.values()), vin, km, true, null, answer.inferenceId());
    }

    /** OBD-II code in any letter case and with separators; OBD-I number only for an OBD-I vehicle. */
    static String validCode(String value, ObdProtocol protocol) {
        if (value == null) {
            return null;
        }
        String code = value.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        if (DtcCode.OBD2.matcher(code).matches()) {
            return code;
        }
        return protocol == ObdProtocol.OBD_I && DtcCode.OBD1.matcher(code).matches() ? code : null;
    }

    static ObdCodeStatus status(String value) {
        if (value == null) {
            return ObdCodeStatus.UNKNOWN;
        }
        try {
            return ObdCodeStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return ObdCodeStatus.UNKNOWN;
        }
    }
}
