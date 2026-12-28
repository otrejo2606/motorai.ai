package ai.motoria.listing.dto;

import jakarta.validation.constraints.Size;

/**
 * Choice of the seller in the sell portal (add-catalogo-vehiculos, design D4): codes picked from the dependent lists.
 * When a level is not in the lists the seller may leave its text instead; that text is recorded as a pending name for
 * the ADMIN and never blocks the listing. All fields are optional; an empty body clears the codes.
 */
public record ListingCatalogRequest(
        @Size(max = 40) String makeCode,
        @Size(max = 120) String modelCode,
        @Size(max = 160) String versionCode,
        @Size(max = 80) String makeText,
        @Size(max = 120) String modelText,
        @Size(max = 120) String versionText) {
}
