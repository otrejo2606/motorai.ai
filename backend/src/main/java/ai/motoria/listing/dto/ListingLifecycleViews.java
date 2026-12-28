package ai.motoria.listing.dto;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.listing.domain.SoldVia;
import ai.motoria.listing.service.AvailabilityTokens;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Requests and views of the listing lifecycle added by add-captacion-mercado (D1, D3).
 */
public final class ListingLifecycleViews {

    private ListingLifecycleViews() {
    }

    /** POST /listings/{id}/sold; {@code soldVia} is optional ("prefiero no decir" when null). */
    public record SoldRequest(SoldVia soldVia) {
    }

    /** PATCH /listings/{id}/return-to-seller: what the seller has to fix, in plain text. */
    public record ReturnToSellerRequest(@NotBlank @Size(max = 400) String reason) {
    }

    /** PUT /listings/{id}/price. */
    public record PriceRequest(
            @NotNull @DecimalMin(value = "1", message = "must be positive")
            @DecimalMax("9999999999") @Digits(integer = 12, fraction = 2) BigDecimal price) {
    }

    /** The one-click link from the e-mail: what it would do, shown before the person confirms it. */
    public record AvailabilityLink(
            UUID listingId,
            String title,
            BigDecimal price,
            String currency,
            ListingStatus status,
            AvailabilityTokens.Action action,
            Instant expiresAt) {
    }
}
