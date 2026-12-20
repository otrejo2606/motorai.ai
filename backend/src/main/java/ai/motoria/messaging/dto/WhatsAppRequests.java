package ai.motoria.messaging.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Requests of the WhatsApp backoffice (add-whatsapp-asistente). */
public final class WhatsAppRequests {

    private WhatsAppRequests() {
    }

    public record Reply(@NotBlank @Size(max = 4096) String text) {
    }

    /** Simulator only: a message as if a customer had written from this phone. */
    public record SimulatedInbound(@NotBlank @Size(max = 30) String phone, @Size(max = 120) String name,
                                   @NotBlank @Size(max = 4096) String text) {
    }
}
