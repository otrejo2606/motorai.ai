package ai.motoria.common.port;

import java.util.Collection;
import java.util.Map;
import java.util.Set;

/**
 * Implemented by {@code catalog} (add-lectura-obd, design D1). The catalog of trouble codes hangs from the makes of the
 * vehicle catalog; the inspection module reads it only through this port.
 */
public interface DtcCatalogPort {

    /**
     * Protocol of a vehicle by its year: OBD_I before the make's own cut (catalog.obd_make_setting) or, without one,
     * before the configured cut (1996); OBD_II otherwise or when the year is unknown.
     */
    ObdProtocol protocolFor(String makeCode, Integer year);

    /**
     * Best active entry of each code within the protocol: the make's (covering the year), then the generic one (OBD-II
     * only). Codes without an entry are left out.
     */
    Map<String, DtcCatalogHit> resolve(ObdProtocol protocol, Collection<String> codes, String makeCode, Integer year);

    /** OBD-I codes the catalog knows for the make (and year): the only bare numbers a report may contribute. */
    Set<String> knownObd1Codes(String makeCode, Integer year);
}
