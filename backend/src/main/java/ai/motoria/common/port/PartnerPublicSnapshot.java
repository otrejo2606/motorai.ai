package ai.motoria.common.port;

import java.util.UUID;

/**
 * Public data of a partner for the inspection report (no legal id, no contact data).
 *
 * @param kind CAR_WASH, WORKSHOP or PHOTO_CENTER
 */
public record PartnerPublicSnapshot(
        UUID id,
        String name,
        String kind,
        String province) {
}
