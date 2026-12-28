package ai.motoria.inspection.domain;

import ai.motoria.common.port.ObdProtocol;

/**
 * A code resolved against the catalog and the severity rules (add-lectura-obd, design D3).
 *
 * @param system      null when unknown (OBD-I without catalog system)
 * @param description catalog description, null when the catalog does not have the code
 * @param source      source of the catalog description (for example "SAE J2012-DA" or "Motoria (demo)")
 * @param makeCode    make of the catalog entry; null for a generic one or when not catalogued
 * @param rule        rule that set the severity: CATALOG, a rule key of {@link DtcSeverityPolicy}, MANUFACTURER or DEFAULT
 */
public record DtcResolution(
        ObdProtocol protocol,
        String code,
        DtcSystem system,
        String description,
        DtcSeverity severity,
        String source,
        String makeCode,
        String rule,
        boolean manufacturerSpecific) {

    public boolean catalogued() {
        return description != null;
    }
}
