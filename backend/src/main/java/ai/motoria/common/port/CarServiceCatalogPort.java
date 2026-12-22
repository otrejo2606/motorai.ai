package ai.motoria.common.port;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Implemented by {@code carservice} (add-servicios-carro): the parts module names the services of a mixed pack (a kit of
 * Motoria with services) in the backoffice without reading the services schema.
 */
public interface CarServiceCatalogPort {

    /** Title and partner of each existing service; unknown ids are left out. */
    Map<UUID, String> describe(Collection<UUID> serviceIds);
}
