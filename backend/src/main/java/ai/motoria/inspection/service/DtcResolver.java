package ai.motoria.inspection.service;

import ai.motoria.common.port.DtcCatalogHit;
import ai.motoria.common.port.DtcCatalogPort;
import ai.motoria.common.port.ObdProtocol;
import ai.motoria.inspection.domain.DtcCode;
import ai.motoria.inspection.domain.DtcResolution;
import ai.motoria.inspection.domain.DtcSeverity;
import ai.motoria.inspection.domain.DtcSeverityPolicy;
import ai.motoria.inspection.domain.DtcSystem;
import ai.motoria.inspection.domain.ObdCodeStatus;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Collection;
import java.util.Map;
import java.util.Set;

/**
 * Resolves codes of an inspection against the catalog by make (through {@link DtcCatalogPort}) and Motoria's severity
 * rules (add-lectura-obd, design D3).
 */
@ApplicationScoped
public class DtcResolver {

    @Inject
    DtcCatalogPort catalogPort;

    @Inject
    ObdSettings settings;

    public ObdProtocol protocolFor(ObdVehicle vehicle) {
        return catalogPort.protocolFor(vehicle.makeCode(), vehicle.modelYear());
    }

    public Set<String> knownObd1Codes(ObdVehicle vehicle) {
        return catalogPort.knownObd1Codes(vehicle.makeCode(), vehicle.modelYear());
    }

    /** Catalog entries of the codes (codes in OBD-I format are looked up as OBD-I, the rest as OBD-II). */
    public Map<String, DtcCatalogHit> lookup(Collection<String> codes, ObdVehicle vehicle) {
        Map<String, DtcCatalogHit> hits = new java.util.HashMap<>();
        Set<String> obd1 = codes.stream().filter(code -> DtcCode.protocolOf(code) == ObdProtocol.OBD_I)
                .collect(java.util.stream.Collectors.toSet());
        Set<String> obd2 = codes.stream().filter(code -> DtcCode.protocolOf(code) == ObdProtocol.OBD_II)
                .collect(java.util.stream.Collectors.toSet());
        if (!obd2.isEmpty()) {
            hits.putAll(catalogPort.resolve(ObdProtocol.OBD_II, obd2, vehicle.makeCode(), vehicle.modelYear()));
        }
        if (!obd1.isEmpty() && vehicle.makeCode() != null) {
            hits.putAll(catalogPort.resolve(ObdProtocol.OBD_I, obd1, vehicle.makeCode(), vehicle.modelYear()));
        }
        return hits;
    }

    public DtcResolution resolve(String code, ObdCodeStatus status, DtcCatalogHit hit) {
        return resolve(code, status, hit, settings.defaultSeverity());
    }

    static DtcResolution resolve(String code, ObdCodeStatus status, DtcCatalogHit hit, DtcSeverity fallback) {
        DtcSeverity catalogSeverity = hit == null || hit.severity() == null ? null : DtcSeverity.valueOf(hit.severity());
        DtcSeverityPolicy.Result result = DtcSeverityPolicy.evaluate(code, status, catalogSeverity, hit != null, fallback);
        DtcSystem system = hit != null && hit.system() != null ? DtcSystem.valueOf(hit.system()) : DtcCode.system(code);
        return new DtcResolution(DtcCode.protocolOf(code), code, system, hit == null ? null : hit.description(),
                result.severity(), hit == null ? null : hit.source(), hit == null ? null : hit.makeCode(), result.rule(),
                DtcCode.isManufacturerSpecific(code));
    }

    public boolean critical(ObdCodeStatus status, DtcSeverity severity) {
        return ai.motoria.inspection.domain.ObdCriticality.critical(status, severity, settings.sealCriticalMinSeverity());
    }
}
