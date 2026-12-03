package ai.motoria.notary.dto;

import ai.motoria.notary.domain.Province;

import java.util.UUID;

/**
 * Professional data of an allied notary: what the parties of a transfer and the backoffice need to reach the notary.
 */
public record TransferNotaryResponse(
        UUID applicationId,
        String fullName,
        String officeName,
        Province officeProvince,
        String professionalPhone,
        String professionalEmail) {
}
