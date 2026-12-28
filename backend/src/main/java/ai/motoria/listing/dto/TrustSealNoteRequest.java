package ai.motoria.listing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Note of the backoffice when it reports a new damage or lifts a suspension of the seal (add-sello-trust-verified D7). */
public record TrustSealNoteRequest(@NotBlank @Size(max = 500) String note) {
}
