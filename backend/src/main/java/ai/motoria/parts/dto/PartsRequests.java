package ai.motoria.parts.dto;

import ai.motoria.parts.domain.AttributeDef;
import ai.motoria.parts.domain.DeliveryOption;
import ai.motoria.parts.domain.DriveRequirement;
import ai.motoria.parts.domain.PaymentMode;
import ai.motoria.parts.domain.ProductCondition;
import ai.motoria.parts.domain.StoreKind;
import ai.motoria.parts.domain.TireUsage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Requests of the marketplace «Accesorios y repuestos» (add-marketplace-accesorios). */
public final class PartsRequests {

    private PartsRequests() {
    }

    public record StoreProfile(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 200) String legalName,
            @NotBlank @Size(min = 6, max = 40) String legalId,
            StoreKind kind,
            @NotBlank @Size(max = 40) String province,
            @NotBlank @Size(max = 60) String canton,
            @NotBlank @Size(max = 300) String address,
            @NotBlank @Size(max = 30) String phone,
            @NotBlank @Email @Size(max = 200) String email,
            @Size(max = 40) String bankAccount) {
    }

    /** What the store itself changes: its profile and whether it accepts payment at the store. */
    public record StoreSettings(@NotNull @Valid StoreProfile profile, boolean payInStore) {
    }

    /** {@code commissionPct} null: the percentage of each category. */
    public record ApproveStore(@DecimalMin("0") @DecimalMax("50") BigDecimal commissionPct) {
    }

    /** Percentage of the whole store (null: each category's) and per category of this store (null removes it). */
    public record Commission(@DecimalMin("0") @DecimalMax("50") BigDecimal commissionPct,
                             Map<String, BigDecimal> categories) {
    }

    public record Reason(@NotBlank @Size(min = 5, max = 500) String reason) {
    }

    public record AddOperator(@NotBlank @Email @Size(max = 200) String email) {
    }

    public record SaveCategory(
            @Size(max = 40) String code,
            @Size(max = 40) String parentCode,
            @NotBlank @Size(max = 80) String nameEs,
            @NotBlank @Size(max = 80) String nameEn,
            @NotBlank @Size(max = 30) String icon,
            @Min(0) @Max(9999) int sortOrder,
            boolean active,
            boolean installable,
            boolean tireSizing,
            @NotNull List<ProductCondition> conditions,
            @DecimalMin("0") @DecimalMax("50") BigDecimal commissionPct,
            @Size(max = 20) List<AttributeDef> attributes,
            @Size(max = 200) String tiveMatch) {
    }

    public record Fit(@NotBlank @Size(max = 120) String make, @Size(max = 160) String model, Integer from,
                      Integer to) {
    }

    /** A product. Tire size and use only in a category that uses the tire size; attributes per category. */
    public record SaveOffer(
            @NotBlank @Size(max = 40) String category,
            @NotNull ProductCondition condition,
            @NotNull UUID brandId,
            @NotBlank @Size(max = 80) String line,
            @Size(max = 40) String sku,
            Integer width,
            Integer profile,
            Integer rim,
            Integer loadIndex,
            @Size(max = 2) String speedIndex,
            TireUsage usage,
            Integer dotYear,
            Map<String, String> attributes,
            boolean universal,
            @Size(max = 40) List<@Valid Fit> compat,
            @Size(max = 6) List<@Size(max = 500) String> photos,
            @Min(0) @Max(120) Integer warrantyMonths,
            @NotNull BigDecimal price,
            @Min(0) int stock,
            boolean installAtStore,
            boolean pickup,
            boolean shipping,
            BigDecimal installPrice,
            BigDecimal alignmentPrice,
            BigDecimal shippingPrice,
            @NotBlank @Size(max = 40) String province,
            @NotBlank @Size(max = 60) String canton,
            @Size(max = 1000) String description,
            DriveRequirement requiredDrive,
            @Size(max = 12) List<@Size(max = 30) String> bodyTypes,
            @Size(max = 120) String fitNote) {
    }

    /** CSV text (UTF-8, comma or semicolon); {@code apply} false only validates. */
    public record ImportOffers(@NotBlank @Size(max = 500_000) String csv, boolean apply) {
    }

    public record Sponsor(@NotNull LocalDate from, @NotNull LocalDate until) {
    }

    public record SaveBrand(@NotBlank @Size(max = 60) String name, boolean active, @Min(0) @Max(9999) int sortOrder) {
    }

    /** Image as base64: a brand logo (PNG, JPEG or SVG) or a product photo (PNG, JPEG or WEBP read as JPEG). */
    public record Logo(@Size(max = 200) String fileName, @NotBlank @Size(max = 8_000_000) String contentBase64) {
    }

    public record LogoSwitch(boolean enabled) {
    }

    /** A line of the cart: {@code install} at the store, {@code alignment} for tires installed at the store. */
    public record CartItem(@NotNull UUID offerId, @Min(1) @Max(20) int quantity, boolean install, boolean alignment,
                           UUID kitId) {

        /** A line without kit. */
        public CartItem(UUID offerId, int quantity, boolean install, boolean alignment) {
            this(offerId, quantity, install, alignment, null);
        }
    }

    /** Checkout of the products of one store (one order and one payment per store). */
    public record PlaceOrder(
            @NotEmpty @Size(max = 10) List<@Valid CartItem> items,
            @NotNull DeliveryOption delivery,
            PaymentMode paymentMode,
            UUID workshopId,
            @NotNull LocalDate preferredDate,
            UUID garageCarId,
            @Size(max = 500) String note) {
    }

    /** add-accesorios-compatibles: the checkout of several stores at once (one order per store, one charge). */
    public record PlacePurchase(@NotEmpty @Size(max = 5) List<@Valid @NotNull PlaceOrder> orders) {
    }

    public record Note(@Size(max = 500) String note) {
    }

    public record Cancel(@Size(max = 500) String reason) {
    }

    public record ResolveReturn(boolean accept, @Size(max = 500) String note) {
    }

    /** The bank transfer that pays (or collects) a settlement. */
    public record MarkPaid(@NotBlank @Size(max = 80) String transferReference, @NotNull LocalDate transferDate,
                           @Size(max = 1000) String note) {
    }
}
