package ai.motoria.listing.dto;

import jakarta.validation.constraints.Size;

/**
 * WhatsApp of the seller for one listing (add-plan-maestro-comercial D2): 8 digits (Costa Rica) or with the country
 * code; null or blank removes it.
 */
public record ContactWhatsappRequest(@Size(max = 24) String whatsapp) {
}
