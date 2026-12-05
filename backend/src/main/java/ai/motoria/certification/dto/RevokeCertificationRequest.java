package ai.motoria.certification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RevokeCertificationRequest(
        @NotBlank @Size(min = 5, max = 500) String reason) {
}
