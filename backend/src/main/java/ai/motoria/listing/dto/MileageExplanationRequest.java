package ai.motoria.listing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The seller explains why the declared mileage differs from the technical review card or the history. */
public record MileageExplanationRequest(@NotBlank @Size(min = 10, max = 1000) String explanation) {
}
