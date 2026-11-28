package ai.motoria.notary.dto;

import jakarta.validation.constraints.Size;

/**
 * Optional note when an ADMIN reinstates a suspended notary.
 */
public record NotaryReinstateRequest(@Size(max = 1000) String reason) {
}
