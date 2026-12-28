package ai.motoria.listing.mapper;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.domain.CertificationLevel;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingPhoto;
import ai.motoria.listing.domain.TechnicalSpecs;
import ai.motoria.listing.dto.ListingCatalogResponse;
import ai.motoria.listing.dto.ListingCertificationResponse;
import ai.motoria.listing.dto.ListingEquipmentResponse;
import ai.motoria.listing.dto.ListingPhotoResponse;
import ai.motoria.listing.dto.ListingMileageReviewResponse;
import ai.motoria.listing.dto.ListingPlaceResponse;
import ai.motoria.listing.dto.ListingPublicationResponse;
import ai.motoria.listing.dto.ListingResponse;
import ai.motoria.listing.dto.ListingSummaryResponse;
import ai.motoria.listing.dto.ListingTrustSealResponse;
import ai.motoria.listing.dto.ListingVehicleAttributeResponse;
import ai.motoria.listing.dto.ListingVehicleResponse;
import ai.motoria.listing.dto.PhotoReviewItemResponse;
import org.mapstruct.Mapper;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Mapper(componentModel = "cdi")
public interface ListingMapper {

    String COVER_SLOT = "FRONT";

    /**
     * Registry attributes shown to the public (VIN and engine number are kept for the owner and the backoffice).
     */
    Set<String> PUBLIC_ATTRIBUTES = Set.of(
            "BRAND", "MODEL", "STYLE", "YEAR", "COLOR", "DISPLACEMENT_CC", "FUEL", "DRIVETRAIN", "DOORS", "CAPACITY");

    /**
     * @param privileged owner or backoffice: includes the angle check, the reading anomaly and the analyst decision
     *                   (add-captura-guiada-fotos); public viewers only get the slot and the public copy
     */
    default ListingPhotoResponse toPhotoResponse(ListingPhoto photo, boolean privileged) {
        if (!privileged) {
            return new ListingPhotoResponse(photo.getSlot(), photo.getMediaId(), photo.getPublicUrl(),
                    null, null, null, false, null, null, null, null);
        }
        return new ListingPhotoResponse(
                photo.getSlot(),
                photo.getMediaId(),
                photo.getPublicUrl(),
                photo.getAngleStatus(),
                photo.getDetectedSlot(),
                photo.getAngleConfidence(),
                photo.mustBeRepeated(),
                photo.repeatReason(),
                photo.getReadingAnomaly(),
                photo.getReviewDecision(),
                photo.getAngleCheckedAt());
    }

    /**
     * @param privileged owner or backoffice: includes seller id, price recommendation and private registry attributes
     */
    default ListingResponse toResponse(Listing listing, VehicleSnapshot vehicle, boolean privileged) {
        return new ListingResponse(
                listing.getId(),
                listing.getStatus(),
                listing.getTitle(),
                listing.getDescription(),
                listing.getCategory(),
                privileged ? listing.getSellerId() : null,
                privileged ? listing.getVehicleId() : null,
                listing.priceFor(privileged),
                listing.getCurrency(),
                privileged && listing.getRecommendedPriceRange() != null ? listing.getRecommendedPriceRange().getMin() : null,
                privileged && listing.getRecommendedPriceRange() != null ? listing.getRecommendedPriceRange().getMax() : null,
                listing.getModelYear(),
                listing.getMileage(),
                listing.getBrand(),
                listing.getModel(),
                listing.getFuel(),
                listing.getProvince(),
                listing.getTransmission(),
                listing.getTrustLevel(),
                listing.isNegotiable(),
                listing.getMaintenanceHistory(),
                toEquipmentResponse(listing),
                vehicle == null ? null : toVehicleResponse(vehicle, privileged),
                listing.getPhotos().stream()
                        .sorted(Comparator.comparing(ListingPhoto::getSlot))
                        .map(photo -> toPhotoResponse(photo, privileged))
                        .toList(),
                listing.getPublishedAt(),
                listing.getCreatedAt(),
                listing.getUpdatedAt(),
                listing.getAcceptsTradeIn(),
                listing.getCondition(),
                listing.getPlateLastDigit(),
                listing.isIncludesNotarialTransfer(),
                listing.getTransferCostPayer(),
                toCertification(listing),
                toCatalog(listing),
                listing.featuredUntil(Instant.now()).orElse(null),
                priceDropShown(listing) ? listing.getPreviousPrice() : null,
                priceDropShown(listing) ? listing.getPriceDroppedAt() : null,
                listing.getAvailabilityConfirmedAt(),
                listing.getPausedAt(),
                listing.getSoldVia(),
                privileged ? toPublication(listing) : null,
                listing.getSellerKind(),
                listing.getStock(),
                toTrustSeal(listing, privileged),
                listing.getPublicCode(),
                listing.getContactWhatsapp() != null,
                privileged ? listing.getContactWhatsapp() : null,
                listing.getPlace().map(ListingPlaceResponse::of).orElse(null),
                ListingMileageReviewResponse.of(listing, privileged));
    }

    /** add-sello-trust-verified: computed now from the stored review dates, so an expired review hides the badge. */
    default ListingTrustSealResponse toTrustSeal(Listing listing, boolean privileged) {
        return ListingTrustSealResponse.of(listing.trustSeal(Instant.now()), listing, privileged);
    }

    /** add-publicacion-pagada: the fee comes from configuration and is added by the listing service. */
    default ListingPublicationResponse toPublication(Listing listing) {
        return new ListingPublicationResponse(null, null, listing.isPublicationPaid(),
                !listing.isPublicationPaid() && listing.getPublicationChargeId() != null, null,
                listing.getRegistryCheckStatus(), listing.getSellerOwnership(), listing.registryCorrectionList());
    }

    /**
     * Catalog codes (add-catalogo-vehiculos); null while not even the make matched.
     */
    default ListingCatalogResponse toCatalog(Listing listing) {
        if (listing.getCatalogMakeCode() == null) {
            return null;
        }
        return new ListingCatalogResponse(listing.getCatalogMakeCode(), listing.getCatalogModelCode(),
                listing.getCatalogVersionCode());
    }

    /**
     * Only a certificate still valid now is shown (add-inspeccion-ia-certificacion design D8).
     */
    default ListingCertificationResponse toCertification(Listing listing) {
        Optional<CertificationLevel> level = listing.activeCertificationLevel(Instant.now());
        return level.map(value -> new ListingCertificationResponse(listing.getCertificationId(),
                listing.getInspectionId(), value, listing.getCertifiedUntil())).orElse(null);
    }

    /**
     * Declared equipment (add-caracteristicas-vehiculo): public, features in catalog order.
     */
    default ListingEquipmentResponse toEquipmentResponse(Listing listing) {
        TechnicalSpecs specs = listing.getTechnicalSpecs();
        return new ListingEquipmentResponse(
                listing.getFeatures(),
                listing.getFeaturesExtra(),
                listing.getTaxPaid(),
                listing.getInspectionCurrent(),
                specs.bodyType(),
                specs.drivetrain(),
                specs.usage(),
                specs.cargoBodyType(),
                specs.cargoCapacityKg(),
                specs.axles(),
                specs.cabType(),
                specs.doors(),
                specs.seats(),
                specs.exteriorColor(),
                specs.interiorColor(),
                specs.engineDisplacementCc(),
                specs.cylinders(),
                specs.origin(),
                specs.electricRangeKm(),
                ai.motoria.listing.domain.ListingEquipmentPolicy.commercialApplies(specs, listing.getCategory()),
                TechnicalSpecs.electricApplies(listing.getFuel()));
    }

    /**
     * Item of the analyst tray of the angle check (add-captura-guiada-fotos).
     */
    default PhotoReviewItemResponse toReviewItem(ListingPhoto photo) {
        Listing listing = photo.getListing();
        return new PhotoReviewItemResponse(
                listing.getId(),
                listing.getStatus(),
                listing.getVehicleId(),
                listing.getMileage(),
                photo.getSlot(),
                photo.getMediaId(),
                photo.getPublicUrl(),
                photo.getAngleStatus(),
                photo.getDetectedSlot(),
                photo.getAngleConfidence(),
                photo.getAngleReason(),
                photo.getAngleModelVersion(),
                photo.getReadVin(),
                photo.getReadOdometerKm(),
                photo.getReadingAnomaly(),
                photo.getReviewDecision(),
                photo.getReviewReason(),
                photo.getAngleCheckedAt(),
                photo.getUpdatedAt());
    }

    /**
     * @param privileged owner or backoffice. Anyone else gets no vehicle id (security audit S4): it is an internal
     *                   identifier the public page does not use, the same rule as {@code vehicleId} of the listing.
     */
    default ListingVehicleResponse toVehicleResponse(VehicleSnapshot vehicle, boolean privileged) {
        List<ListingVehicleAttributeResponse> attributes = vehicle.attributes().stream()
                .filter(attribute -> privileged || PUBLIC_ATTRIBUTES.contains(attribute.key()))
                .map(attribute -> new ListingVehicleAttributeResponse(
                        attribute.key(), attribute.value(), attribute.source(), attribute.verified()))
                .toList();
        return new ListingVehicleResponse(
                privileged ? vehicle.id() : null,
                vehicle.countryCode(),
                vehicle.status(),
                vehicle.transferBlocked(),
                vehicle.transferBlockReason(),
                vehicle.registryCheckedAt(),
                attributes,
                vehicle.registryDataVisible());
    }

    /** Public card: never the vehicle id (it opens the vehicle record, which is only for its sellers). */
    default ListingSummaryResponse toSummary(Listing listing) {
        return toSummary(listing, false);
    }

    /**
     * @param privileged owner or backoffice: includes the vehicle id (to resume the sell wizard)
     */
    default ListingSummaryResponse toSummary(Listing listing, boolean privileged) {
        String cover = listing.findPhoto(COVER_SLOT)
                .or(() -> listing.getPhotos().stream().findFirst())
                .map(ListingPhoto::getPublicUrl)
                .orElse(null);
        Optional<CertificationLevel> active = listing.activeCertificationLevel(Instant.now());
        return new ListingSummaryResponse(
                listing.getId(),
                listing.getStatus(),
                listing.getTitle(),
                publicPrice(listing),
                listing.getCurrency(),
                listing.getModelYear(),
                listing.getMileage(),
                listing.getBrand(),
                listing.getModel(),
                listing.getProvince(),
                listing.getTrustLevel(),
                cover,
                privileged ? listing.getVehicleId() : null,
                listing.getFuel(),
                listing.getTransmission(),
                listing.getTechnicalSpecs().drivetrain(),
                listing.getTechnicalSpecs().bodyType(),
                listing.getTaxPaid(),
                listing.getInspectionCurrent(),
                listing.getAcceptsTradeIn(),
                listing.isNegotiable(),
                listing.getCondition(),
                listing.getPublishedAt(),
                active.orElse(null),
                active.isPresent() ? listing.getCertifiedUntil() : null,
                listing.featuredUntil(Instant.now()).orElse(null),
                priceDropShown(listing) ? listing.getPreviousPrice() : null,
                priceDropShown(listing) ? listing.getPriceDroppedAt() : null,
                listing.getAvailabilityConfirmedAt(),
                listing.getPausedAt(),
                listing.getSoldVia(),
                listing.getCategory(),
                listing.getSellerKind(),
                listing.getStock(),
                listing.getUpdatedAt(),
                toTrustSeal(listing, false),
                listing.getPublicCode(),
                listing.getPlace().map(ListingPlaceResponse::of).orElse(null),
                fairPricePosition(listing));
    }

    /**
     * add-disponibilidad-publica-precio-tarjeta: the stored verdict, only for a published listing with a public price
     * (a «Precio a consultar» listing never shows it).
     */
    static String fairPricePosition(Listing listing) {
        if (listing.getStatus() != ListingStatus.PUBLISHED || listing.publicPrice() == null) {
            return null;
        }
        return listing.getFairPricePosition();
    }

    /**
     * add-gama-alta-coleccion: a «Precio a consultar» listing shows no price to the public (null); the price stays
     * stored for the search, the ranges and the owner.
     */
    static java.math.BigDecimal publicPrice(Listing listing) {
        return listing.publicPrice();
    }

    /** The «Bajó de precio» label lasts 14 days (add-captacion-mercado D3). */
    static boolean priceDropShown(Listing listing) {
        return !listing.isPriceOnRequest() && listing.getPriceDroppedAt() != null && listing.getPreviousPrice() != null
                && listing.getPriceDroppedAt().isAfter(Instant.now().minus(PRICE_DROP_LABEL));
    }

    java.time.Duration PRICE_DROP_LABEL = java.time.Duration.ofDays(14);
}
