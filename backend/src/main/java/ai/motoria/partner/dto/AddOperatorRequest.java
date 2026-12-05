package ai.motoria.partner.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * @param userId Keycloak subject of the operator (the PARTNER role is assigned in Keycloak)
 */
public record AddOperatorRequest(
        @NotNull UUID userId) {
}
