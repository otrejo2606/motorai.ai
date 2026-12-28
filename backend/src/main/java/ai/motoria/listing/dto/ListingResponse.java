package ai.motoria.listing.dto;

import ai.motoria.listing.domain.SoldVia;
import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.listing.domain.Fuel;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.domain.SellerKind;
import ai.motoria.listing.domain.VehicleStock;
import ai.motoria.listing.domain.Province;
import ai.motoria.listing.domain.Transmission;
import ai.motoria.listing.domain.TrustLevel;
import ai.motoria.listing.domain.VehicleCondition;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * ListingDetail (design D9, D9.1). Used by GET /listings/{id} and by every seller and backoffice operation.
 * {@code sellerId}, {@code recommendedPriceMin} and {@code recommendedPriceMax} are null for public viewers.
 * {@code equipment} (add-caracteristicas-vehiculo) replaces the former {@code declaredEquipment}; it is public and
 * declared by the seller. {@code acceptsTradeIn} and {@code condition} (add-busqueda-dinamica) are declared by the seller;
 * {@code plateLastDigit} is the only part of the plate that is public ("Placa termina en 7").
 * {@code includesNotarialTransfer} and {@code transferCostPayer} (add-citas-y-compraventa) are public: the badge
 * «Traspaso con notario aliado incluido» and who pays it; the payer is null when the transfer is not included.
 * {@code certification} (add-inspeccion-ia-certificacion) is null when the listing has no valid certificate.
 * {@code catalog} (add-catalogo-vehiculos) carries the canonical codes; null when not even the make matched.
 * {@code publication} (add-publicacion-pagada) is null for public viewers.
 * {@code publicCode} (add-plan-maestro-comercial) is the short code «MOT-2587»; {@code sellerWhatsapp} says whether the
 * seller receives buyers by WhatsApp (the number itself, {@code contactWhatsapp}, only goes to the owner and backoffice).
 * {@code place} (add-ubicacion-cercania): canton, district and approximate point; null when not chosen.
 * {@code mileageReview}: the seller's explanation of a mileage difference; the public only gets an ACCEPTED status.
 */
public record ListingResponse(
        UUID id,
        ListingStatus status,
        String title,
        String description,
        ListingCategory category,
        UUID sellerId,
        UUID vehicleId,
        BigDecimal price,
        String currency,
        BigDecimal recommendedPriceMin,
        BigDecimal recommendedPriceMax,
        Integer modelYear,
        Integer mileage,
        String brand,
        String model,
        Fuel fuel,
        Province province,
        Transmission transmission,
        TrustLevel trustLevel,
        boolean negotiable,
        String maintenanceHistory,
        ListingEquipmentResponse equipment,
        ListingVehicleResponse vehicle,
        List<ListingPhotoResponse> photos,
        Instant publishedAt,
        Instant createdAt,
        Instant updatedAt,
        Boolean acceptsTradeIn,
        VehicleCondition condition,
        Integer plateLastDigit,
        boolean includesNotarialTransfer,
        TransferCostPayer transferCostPayer,
        ListingCertificationResponse certification,
        ListingCatalogResponse catalog,
        Instant featuredUntil,
        BigDecimal previousPrice,
        Instant priceDroppedAt,
        Instant availabilityConfirmedAt,
        Instant pausedAt,
        SoldVia soldVia,
        ListingPublicationResponse publication,
        SellerKind sellerKind,
        VehicleStock stock,
        ListingTrustSealResponse trustSeal,
        String publicCode,
        boolean sellerWhatsapp,
        String contactWhatsapp,
        ListingPlaceResponse place,
        ListingMileageReviewResponse mileageReview) {

    /** Without the mileage review (kilometraje por verificar): the former shape of the detail. */
    public ListingResponse(UUID id, ListingStatus status, String title, String description, ListingCategory category,
                           UUID sellerId, UUID vehicleId, BigDecimal price, String currency,
                           BigDecimal recommendedPriceMin, BigDecimal recommendedPriceMax, Integer modelYear,
                           Integer mileage, String brand, String model, Fuel fuel, Province province,
                           Transmission transmission, TrustLevel trustLevel, boolean negotiable,
                           String maintenanceHistory, ListingEquipmentResponse equipment,
                           ListingVehicleResponse vehicle, List<ListingPhotoResponse> photos, Instant publishedAt,
                           Instant createdAt, Instant updatedAt, Boolean acceptsTradeIn, VehicleCondition condition,
                           Integer plateLastDigit, boolean includesNotarialTransfer, TransferCostPayer transferCostPayer,
                           ListingCertificationResponse certification, ListingCatalogResponse catalog,
                           Instant featuredUntil, BigDecimal previousPrice, Instant priceDroppedAt,
                           Instant availabilityConfirmedAt, Instant pausedAt, SoldVia soldVia,
                           ListingPublicationResponse publication, SellerKind sellerKind, VehicleStock stock,
                           ListingTrustSealResponse trustSeal, String publicCode, boolean sellerWhatsapp,
                           String contactWhatsapp, ListingPlaceResponse place) {
        this(id, status, title, description, category, sellerId, vehicleId, price, currency, recommendedPriceMin,
                recommendedPriceMax, modelYear, mileage, brand, model, fuel, province, transmission, trustLevel,
                negotiable, maintenanceHistory, equipment, vehicle, photos, publishedAt, createdAt, updatedAt,
                acceptsTradeIn, condition, plateLastDigit, includesNotarialTransfer, transferCostPayer, certification,
                catalog, featuredUntil, previousPrice, priceDroppedAt, availabilityConfirmedAt, pausedAt, soldVia,
                publication, sellerKind, stock, trustSeal, publicCode, sellerWhatsapp, contactWhatsapp, place, null);
    }

    /** Without a place (add-ubicacion-cercania): the former shape of the detail. */
    public ListingResponse(UUID id, ListingStatus status, String title, String description, ListingCategory category,
                           UUID sellerId, UUID vehicleId, BigDecimal price, String currency,
                           BigDecimal recommendedPriceMin, BigDecimal recommendedPriceMax, Integer modelYear,
                           Integer mileage, String brand, String model, Fuel fuel, Province province,
                           Transmission transmission, TrustLevel trustLevel, boolean negotiable,
                           String maintenanceHistory, ListingEquipmentResponse equipment,
                           ListingVehicleResponse vehicle, List<ListingPhotoResponse> photos, Instant publishedAt,
                           Instant createdAt, Instant updatedAt, Boolean acceptsTradeIn, VehicleCondition condition,
                           Integer plateLastDigit, boolean includesNotarialTransfer, TransferCostPayer transferCostPayer,
                           ListingCertificationResponse certification, ListingCatalogResponse catalog,
                           Instant featuredUntil, BigDecimal previousPrice, Instant priceDroppedAt,
                           Instant availabilityConfirmedAt, Instant pausedAt, SoldVia soldVia,
                           ListingPublicationResponse publication, SellerKind sellerKind, VehicleStock stock,
                           ListingTrustSealResponse trustSeal, String publicCode, boolean sellerWhatsapp,
                           String contactWhatsapp) {
        this(id, status, title, description, category, sellerId, vehicleId, price, currency, recommendedPriceMin,
                recommendedPriceMax, modelYear, mileage, brand, model, fuel, province, transmission, trustLevel,
                negotiable, maintenanceHistory, equipment, vehicle, photos, publishedAt, createdAt, updatedAt,
                acceptsTradeIn, condition, plateLastDigit, includesNotarialTransfer, transferCostPayer, certification,
                catalog, featuredUntil, previousPrice, priceDroppedAt, availabilityConfirmedAt, pausedAt, soldVia,
                publication, sellerKind, stock, trustSeal, publicCode, sellerWhatsapp, contactWhatsapp,
                (ListingPlaceResponse) null);
    }

    /** The same listing with another publication block (fee from configuration, checkout of the submit). */
    public ListingResponse withPublication(ListingPublicationResponse publication) {
        return new ListingResponse(id, status, title, description, category, sellerId, vehicleId, price, currency,
                recommendedPriceMin, recommendedPriceMax, modelYear, mileage, brand, model, fuel, province, transmission,
                trustLevel, negotiable, maintenanceHistory, equipment, vehicle, photos, publishedAt, createdAt, updatedAt,
                acceptsTradeIn, condition, plateLastDigit, includesNotarialTransfer, transferCostPayer, certification,
                catalog, featuredUntil, previousPrice, priceDroppedAt, availabilityConfirmedAt, pausedAt, soldVia,
                publication, sellerKind, stock, trustSeal, publicCode, sellerWhatsapp, contactWhatsapp, place,
                mileageReview);
    }
}
