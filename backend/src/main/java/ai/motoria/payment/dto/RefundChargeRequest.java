package ai.motoria.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** ADMIN refund of a paid charge; the reason stays on the charge as part of the trail. */
public record RefundChargeRequest(@NotBlank @Size(max = 300) String reason) {
}
