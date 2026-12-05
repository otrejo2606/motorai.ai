package ai.motoria.partner.dto;

import jakarta.validation.constraints.NotNull;

/**
 * The administrator confirms the legal documents and the protocol training (red-aliados "Registro y habilitacion").
 */
public record ApprovePartnerRequest(
        @NotNull Boolean documentsVerified,
        @NotNull Boolean protocolTrained) {
}
