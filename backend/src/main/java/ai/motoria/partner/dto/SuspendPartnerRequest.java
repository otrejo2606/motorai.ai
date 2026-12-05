package ai.motoria.partner.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SuspendPartnerRequest(
        @NotBlank @Size(min = 5, max = 500) String reason) {
}
