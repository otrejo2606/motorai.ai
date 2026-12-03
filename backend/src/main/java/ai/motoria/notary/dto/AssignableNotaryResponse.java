package ai.motoria.notary.dto;

import ai.motoria.notary.domain.Province;

import java.util.UUID;

/**
 * A notary the backoffice may assign today: ACTIVE, with habilitation and policy in force.
 */
public record AssignableNotaryResponse(
        UUID applicationId,
        String fullName,
        String officeName,
        Province officeProvince) {
}
