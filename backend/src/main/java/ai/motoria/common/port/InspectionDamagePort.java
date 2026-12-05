package ai.motoria.common.port;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Implemented by {@code inspection} (add-comparador-precio, design D5). The fair price and the comparator read the
 * damages of the inspection behind a valid certificate; listings without one have no entry (damages unknown).
 */
public interface InspectionDamagePort {

    /**
     * @param inspectionIds inspections of valid certificates (completed); null ids are ignored
     * @return damages by inspection id; an inspection without counting findings maps to {@link DamageSummary#NONE}
     */
    Map<UUID, DamageSummary> summarize(Collection<UUID> inspectionIds);
}
