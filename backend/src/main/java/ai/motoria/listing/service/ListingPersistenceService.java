package ai.motoria.listing.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.GeoPlace;
import ai.motoria.common.port.GeoPlacePort;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.security.Roles;
import ai.motoria.listing.domain.DeclaredEquipment;
import ai.motoria.listing.domain.Fuel;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.domain.PlateDigit;
import ai.motoria.listing.domain.PriceRange;
import ai.motoria.listing.domain.TrustLevel;
import ai.motoria.listing.domain.VehicleCondition;
import ai.motoria.listing.dto.CreateListingRequest;
import ai.motoria.listing.dto.ListingEquipmentRequest;
import ai.motoria.listing.dto.ListingResponse;
import ai.motoria.listing.dto.UpdateListingRequest;
import ai.motoria.listing.event.ListingEventProducer;
import ai.motoria.listing.exception.ListingErrorCodes;
import ai.motoria.listing.exception.ListingInvalidStateException;
import ai.motoria.listing.mapper.ListingMapper;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
class ListingPersistenceService {

    @Inject
    CurrentUser currentUser;

    @Inject
    ListingRepository listingRepository;

    @Inject
    ListingMapper listingMapper;

    @Inject
    ListingEventProducer listingEventProducer;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    ListingVehicleViews listingVehicleViews;

    @Inject
    ListingAccess listingAccess;

    @Inject
    ListingCatalogService listingCatalogService;

    @Inject
    GeoPlacePort geoPlacePort;

    @Inject
    ListingPriceNormalizer priceNormalizer;

    @ConfigProperty(name = "motoria.listing.default-currency", defaultValue = "CRC")
    String defaultCurrency;

    /**
     * Creates the DRAFT listing prefilled with the vehicle registry data (task 6.2).
     */
    @Transactional
    public ListingResponse persistListing(CreateListingRequest request, UUID sellerId, PriceRange priceRange) {
        VehicleSnapshot vehicle = vehicleRegistryPort.findVehicle(request.vehicleId())
                .orElseThrow(() -> new BusinessRuleException(ListingErrorCodes.LISTING_VEHICLE_NOT_FOUND, "Vehicle not found"));
        // Only a claimant of the plate starts a listing on it: a vehicle id is not a key to someone else's car.
        if (!vehicleRegistryPort.isClaimedBy(vehicle.id(), sellerId)) {
            throw new BusinessRuleException(ListingErrorCodes.LISTING_VEHICLE_NOT_FOUND, "Vehicle not found");
        }
        if (!listingRepository.listActiveBySellerAndVehicle(sellerId, vehicle.id()).isEmpty()) {
            throw new InvalidStateException(ListingErrorCodes.LISTING_ALREADY_EXISTS,
                    "There is already an active listing for this vehicle");
        }
        Listing listing = Listing.create(
                sellerId,
                vehicle.id(),
                vehicle.countryCode(),
                ListingCategory.orCar(request.category()),
                request.title(),
                request.description(),
                request.price(),
                currencyOf(request.currency()),
                request.mileage());
        // The draft is prefilled from the registry only when that data is the seller's (their own document or lookup,
        // or verified owner): otherwise they declare it and the registry check of the listing replaces it (R1).
        boolean ownRegistryData = vehicleRegistryPort.ownsRegistryData(vehicle.id(), sellerId);
        if (ownRegistryData) {
            listing.applyVehicleData(
                    vehicle.attribute("BRAND").orElse(null),
                    vehicle.attribute("MODEL").orElse(null),
                    parseYear(vehicle.attribute("YEAR").orElse(null)),
                    Fuel.fromRegistry(vehicle.attribute("FUEL").orElse(null)),
                    vehicle.isRegistryVerified() ? TrustLevel.REGISTRY_VERIFIED : TrustLevel.NONE);
        }
        DeclaredEquipment equipment = resolveEquipment(request.equipment(), listing.getFuel(), listing.getCategory());
        VehicleCondition condition = VehicleCondition.parse(request.condition());
        listing.updateDeclaredData(
                request.title(),
                request.description(),
                request.price(),
                currencyOf(request.currency()),
                request.mileage(),
                request.province(),
                request.transmission(),
                request.maintenanceHistory(),
                Boolean.TRUE.equals(request.negotiable()));
        normalizePrice(listing);
        listing.updateSaleTerms(request.acceptsTradeIn(), condition);
        applyPlace(listing, request.cantonCode(), request.districtCode());
        // Agency or private seller and new or used (add-atajos-agencia-premium): only a dealer may mark it new.
        if (currentUser != null && currentUser.hasRole(Roles.DEALER)) {
            listing.markSoldByDealer();
        }
        listing.markStock(request.stock());
        listing.applyPlateLastDigit(PlateDigit.lastDigit(vehicle.plate()));
        if (equipment != null) {
            listing.updateEquipment(equipment);
        }
        listing.applyRecommendedPriceRange(priceRange);
        try {
            listingRepository.persistAndFlush(listing);
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                throw new InvalidStateException(ListingErrorCodes.LISTING_ALREADY_EXISTS,
                        "There is already an active listing for this vehicle");
            }
            throw exception;
        }
        // Catalog codes from the registry text (add-catalogo-vehiculos): after the insert, so a pending name records an
        // existing listing; never blocks the creation.
        if (ownRegistryData) {
            listingCatalogService.applyRegistry(listing, vehicle);
        }
        listingEventProducer.listingCreated(listing);
        return listingMapper.toResponse(listing, ownRegistryData ? vehicle : vehicle.withoutRegistryData(), true);
    }

    @Transactional
    public ListingResponse applyUpdate(UUID listingId, UpdateListingRequest request, PriceRange priceRange) {
        Listing listing = listingAccess.find(listingId);
        listingAccess.assertOwner(listing);
        if (!listing.isEditable()) {
            throw new ListingInvalidStateException("Only DRAFT listings can be updated");
        }
        if (request.category() != null) {
            listing.changeCategory(request.category());
        }
        DeclaredEquipment equipment = resolveEquipment(request.equipment(), listing.getFuel(), listing.getCategory());
        VehicleCondition condition = VehicleCondition.parse(request.condition());
        VehicleSnapshot vehicle = vehicleRegistryPort.findVehicle(listing.getVehicleId()).orElse(null);
        listing.updateDeclaredData(
                request.title(),
                request.description(),
                request.price(),
                currencyOf(request.currency()),
                request.mileage(),
                request.province(),
                request.transmission(),
                request.maintenanceHistory(),
                Boolean.TRUE.equals(request.negotiable()));
        normalizePrice(listing);
        listing.updateSaleTerms(request.acceptsTradeIn(), condition);
        applyPlace(listing, request.cantonCode(), request.districtCode());
        // A new vehicle is checked again with the new mileage (add-atajos-agencia-premium).
        listing.markStock(request.stock() != null ? request.stock() : listing.getStock());
        if (vehicle != null) {
            // Refreshed on every update, so listings created before V13 get their digit when the seller saves them.
            listing.applyPlateLastDigit(PlateDigit.lastDigit(vehicle.plate()));
            if (listing.getCatalogModelCode() == null && listingVehicleViews.sellerOwnsRegistryData(listing)) {
                // Listings created before V41 or whose names were pending get their codes when the seller saves them.
                listingCatalogService.applyRegistry(listing, vehicle);
            }
        }
        if (equipment != null) {
            listing.updateEquipment(equipment);
        }
        listing.applyRecommendedPriceRange(priceRange);
        listingEventProducer.listingUpdated(listing);
        return listingMapper.toResponse(listing, listingVehicleViews.forOwnerView(listing).orElse(null), true);
    }

    /**
     * Canton and optional district of the listing (add-ubicacion-cercania). Without a canton the stored place is kept
     * while it is of the listing province (the first digit of a canton code is the province), and cleared otherwise.
     * Only the approximate reference point of the place is stored.
     */
    void applyPlace(Listing listing, String cantonCode, String districtCode) {
        if (cantonCode == null || cantonCode.isBlank()) {
            boolean sameProvince = listing.getPlace()
                    .map(place -> listing.getProvince() != null
                            && place.getCantonCode().charAt(0) == (char) ('1' + listing.getProvince().ordinal()))
                    .orElse(true);
            if (!sameProvince) {
                listing.locateIn(null);
            }
            return;
        }
        String district = districtCode == null || districtCode.isBlank() ? null : districtCode.trim();
        GeoPlace place = geoPlacePort.find(cantonCode.trim(), district)
                .orElseThrow(() -> new InvalidRequestException(ListingErrorCodes.LISTING_PLACE_UNKNOWN,
                        "Unknown canton or district", List.of(district == null ? cantonCode : cantonCode + "/" + district)));
        try {
            listing.locateIn(place);
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(ListingErrorCodes.LISTING_PLACE_PROVINCE_MISMATCH,
                    "The canton is not of the listing province", List.of(place.cantonCode()));
        }
    }

    /**
     * Equipment block (add-caracteristicas-vehiculo, design D4): absent leaves the stored block as it is (the declared
     * data step does not send it); present is resolved and checked before anything changes, so an invalid block
     * (HTTP 400) leaves the listing untouched.
     */
    static DeclaredEquipment resolveEquipment(ListingEquipmentRequest request, Fuel fuel) {
        return resolveEquipment(request, fuel, ListingCategory.CAR);
    }

    static DeclaredEquipment resolveEquipment(ListingEquipmentRequest request, Fuel fuel, ListingCategory category) {
        return request == null ? null : ListingEquipmentResolver.resolve(request, fuel, category);
    }

    private String currencyOf(String requested) {
        return requested == null || requested.isBlank() ? defaultCurrency : requested;
    }

    static Integer parseYear(String value) {
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    /** Audit finding 5: the price in both currencies follows every change of the declared price. */
    private void normalizePrice(Listing listing) {
        if (priceNormalizer != null) {
            priceNormalizer.normalize(listing);
        }
    }
}
