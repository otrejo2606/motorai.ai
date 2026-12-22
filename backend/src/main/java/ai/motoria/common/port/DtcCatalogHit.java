package ai.motoria.common.port;

/**
 * Catalog entry of a trouble code for one vehicle (add-lectura-obd, design D1).
 *
 * @param makeCode make of the entry; null for a generic OBD-II entry
 * @param system   POWERTRAIN, CHASSIS, BODY or NETWORK; null when the entry does not say (OBD-I)
 * @param severity CRITICAL, HIGH, MEDIUM, LOW or INFO; null when the entry has none (Motoria's rules decide)
 */
public record DtcCatalogHit(
        String code,
        ObdProtocol protocol,
        String makeCode,
        String system,
        String description,
        String severity,
        String source) {

    public boolean generic() {
        return makeCode == null;
    }
}
