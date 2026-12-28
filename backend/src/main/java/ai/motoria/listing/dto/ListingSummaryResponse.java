package ai.motoria.listing.dto;

import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.domain.SellerKind;
import ai.motoria.listing.domain.VehicleStock;
import ai.motoria.listing.domain.SoldVia;
import ai.motoria.common.domain.ListingStatus;
import ai.motoria.listing.domain.BodyType;
import ai.motoria.listing.domain.CertificationLevel;
import ai.motoria.listing.domain.Drivetrain;
import ai.motoria.listing.domain.Fuel;
import ai.motoria.listing.domain.Province;
import ai.motoria.listing.domain.Transmission;
import ai.motoria.listing.domain.TrustLevel;
import ai.motoria.listing.domain.VehicleCondition;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * ListingSummary (design D9.1 item 4). add-busqueda-dinamica adds what the result card shows: fuel, transmission,
 * drivetrain, body type, the declared marchamo and RTV, trade-in, negotiable price, condition and publication date.
 * Declared values are null when the seller did not declare them. add-inspeccion-ia-certificacion adds
 * {@code certificationLevel} and {@code certifiedUntil}, both null when the listing has no valid certificate.
 * add-promocion-redes adds {@code featuredUntil}, null unless the listing is featured now.
 * add-captacion-mercado adds {@code previousPrice} and {@code priceDroppedAt} (only during the 14 days the «Bajó de
 * precio» label is shown), {@code availabilityConfirmedAt}, {@code pausedAt} and {@code soldVia}.
 * mejoras-ux-revision adds {@code updatedAt}: the backoffice tray sorts by it, so it tells how long a listing waits.
 * add-sello-trust-verified adds {@code trustSeal} (never null; the badge only when its status is ACTIVE).
 * add-ubicacion-cercania adds {@code place}: canton, district and approximate point; null when not chosen.
 * add-disponibilidad-publica-precio-tarjeta adds {@code fairPricePosition}: BELOW, WITHIN or ABOVE, the last fair price
 * verdict stored by the ai module; null when there is none, it has low confidence or the price is not public.
 */
public record ListingSummaryResponse(
        UUID id,
        ListingStatus status,
        String title,
        BigDecimal price,
        String currency,
        Integer modelYear,
        Integer mileage,
        String brand,
        String model,
        Province province,
        TrustLevel trustLevel,
        String coverPhotoUrl,
        UUID vehicleId,
        Fuel fuel,
        Transmission transmission,
        Drivetrain drivetrain,
        BodyType bodyType,
        Boolean taxPaid,
        Boolean inspectionCurrent,
        Boolean acceptsTradeIn,
        boolean negotiable,
        VehicleCondition condition,
        Instant publishedAt,
        CertificationLevel certificationLevel,
        Instant certifiedUntil,
        Instant featuredUntil,
        BigDecimal previousPrice,
        Instant priceDroppedAt,
        Instant availabilityConfirmedAt,
        Instant pausedAt,
        SoldVia soldVia,
        ListingCategory category,
        SellerKind sellerKind,
        VehicleStock stock,
        Instant updatedAt,
        ListingTrustSealResponse trustSeal,
        String publicCode,
        ListingPlaceResponse place,
        String fairPricePosition) {

    /** Without the fair price verdict (add-disponibilidad-publica-precio-tarjeta): the former shape of the summary. */
    public ListingSummaryResponse(UUID id, ListingStatus status, String title, BigDecimal price, String currency,
                                  Integer modelYear, Integer mileage, String brand, String model, Province province,
                                  TrustLevel trustLevel, String coverPhotoUrl, UUID vehicleId, Fuel fuel,
                                  Transmission transmission, Drivetrain drivetrain, BodyType bodyType, Boolean taxPaid,
                                  Boolean inspectionCurrent, Boolean acceptsTradeIn, boolean negotiable,
                                  VehicleCondition condition, Instant publishedAt, CertificationLevel certificationLevel,
                                  Instant certifiedUntil, Instant featuredUntil, BigDecimal previousPrice,
                                  Instant priceDroppedAt, Instant availabilityConfirmedAt, Instant pausedAt,
                                  SoldVia soldVia, ListingCategory category, SellerKind sellerKind, VehicleStock stock,
                                  Instant updatedAt, ListingTrustSealResponse trustSeal, String publicCode,
                                  ListingPlaceResponse place) {
        this(id, status, title, price, currency, modelYear, mileage, brand, model, province, trustLevel, coverPhotoUrl,
                vehicleId, fuel, transmission, drivetrain, bodyType, taxPaid, inspectionCurrent, acceptsTradeIn,
                negotiable, condition, publishedAt, certificationLevel, certifiedUntil, featuredUntil, previousPrice,
                priceDroppedAt, availabilityConfirmedAt, pausedAt, soldVia, category, sellerKind, stock, updatedAt,
                trustSeal, publicCode, place, null);
    }

    /** Without a place (add-ubicacion-cercania): the former shape of the summary. */
    public ListingSummaryResponse(UUID id, ListingStatus status, String title, BigDecimal price, String currency,
                                  Integer modelYear, Integer mileage, String brand, String model, Province province,
                                  TrustLevel trustLevel, String coverPhotoUrl, UUID vehicleId, Fuel fuel,
                                  Transmission transmission, Drivetrain drivetrain, BodyType bodyType, Boolean taxPaid,
                                  Boolean inspectionCurrent, Boolean acceptsTradeIn, boolean negotiable,
                                  VehicleCondition condition, Instant publishedAt, CertificationLevel certificationLevel,
                                  Instant certifiedUntil, Instant featuredUntil, BigDecimal previousPrice,
                                  Instant priceDroppedAt, Instant availabilityConfirmedAt, Instant pausedAt,
                                  SoldVia soldVia, ListingCategory category, SellerKind sellerKind, VehicleStock stock,
                                  Instant updatedAt, ListingTrustSealResponse trustSeal, String publicCode) {
        this(id, status, title, price, currency, modelYear, mileage, brand, model, province, trustLevel, coverPhotoUrl,
                vehicleId, fuel, transmission, drivetrain, bodyType, taxPaid, inspectionCurrent, acceptsTradeIn,
                negotiable, condition, publishedAt, certificationLevel, certifiedUntil, featuredUntil, previousPrice,
                priceDroppedAt, availabilityConfirmedAt, pausedAt, soldVia, category, sellerKind, stock, updatedAt,
                trustSeal, publicCode, null, null);
    }
}
