package ai.motoria.listing.service;

import ai.motoria.common.port.OwnershipMatch;
import ai.motoria.common.port.UserIdentityPort;
import ai.motoria.common.port.UserIdentitySnapshot;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.domain.Fuel;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.TrustLevel;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Applies the verified registry data to a listing (add-publicacion-pagada): the official brand, model, year and fuel
 * replace what the seller declared (each replaced value is reported), and the ownership sets the trust level. The
 * registry never blocks the publication: a seller who is not the owner keeps the listing with low trust (NONE).
 */
@ApplicationScoped
public class ListingRegistryReconciler {

    public static final String BRAND = "BRAND";
    public static final String MODEL = "MODEL";
    public static final String YEAR = "YEAR";
    public static final String FUEL = "FUEL";

    /** LEVEL_2: identity document checked with liveness. */
    static final int VERIFIED_IDENTITY_RANK = 2;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    UserIdentityPort userIdentityPort;

    @Inject
    ListingCatalogService listingCatalogService;

    /**
     * @param verified    the vehicle has verified registry data and it was applied
     * @param ownership   whether the seller is the registry owner (UNKNOWN without verified data or identity)
     * @param corrections declared values the registry replaced
     */
    public record Outcome(boolean verified, OwnershipMatch ownership, List<String> corrections) {
    }

    /**
     * @param vehicle the vehicle snapshot, or null when it cannot be read
     */
    public Outcome reconcile(Listing listing, VehicleSnapshot vehicle) {
        if (vehicle == null || !vehicle.isRegistryVerified()) {
            listing.updateTrustLevel(TrustLevel.NONE);
            return new Outcome(false, OwnershipMatch.UNKNOWN, List.of());
        }
        String brand = vehicle.attribute("BRAND").orElse(null);
        String model = vehicle.attribute("MODEL").orElse(null);
        Integer year = ListingPersistenceService.parseYear(vehicle.attribute("YEAR").orElse(null));
        Fuel fuel = Fuel.fromRegistry(vehicle.attribute("FUEL").orElse(null));

        List<String> corrections = new ArrayList<>();
        if (differs(listing.getBrand(), brand)) {
            corrections.add(BRAND);
        }
        if (differs(listing.getModel(), model)) {
            corrections.add(MODEL);
        }
        if (listing.getModelYear() != null && year != null && !listing.getModelYear().equals(year)) {
            corrections.add(YEAR);
        }
        if (listing.getFuel() != null && fuel != null && listing.getFuel() != fuel) {
            corrections.add(FUEL);
        }

        OwnershipMatch ownership = ownership(listing);
        // A value the registry does not give keeps what the seller declared.
        listing.applyVehicleData(
                brand != null ? brand : listing.getBrand(),
                model != null ? model : listing.getModel(),
                year != null ? year : listing.getModelYear(),
                fuel != null ? fuel : listing.getFuel(),
                ownership == OwnershipMatch.MATCH ? TrustLevel.REGISTRY_VERIFIED : TrustLevel.NONE);
        listing.updateSellerOwnership(ownership);
        // Catalog codes from the official text (add-catalogo-vehiculos, design D4); never blocks the publication.
        listingCatalogService.applyRegistry(listing, vehicle);
        return new Outcome(true, ownership, List.copyOf(corrections));
    }

    private OwnershipMatch ownership(Listing listing) {
        // Only a verified identity number (document checked with liveness) proves the ownership: a number typed in
        // the profile would let anyone become REGISTRY_VERIFIED with the owner's identity number.
        return userIdentityPort.findIdentity(listing.getSellerId())
                .filter(identity -> identity.identityRank() >= VERIFIED_IDENTITY_RANK)
                .map(UserIdentitySnapshot::idNumberHash)
                .map(hash -> vehicleRegistryPort.checkOwnership(listing.getVehicleId(), hash))
                .orElse(OwnershipMatch.UNKNOWN);
    }

    /** Only a declared value can be corrected; spaces, case and accents do not count as a difference. */
    static boolean differs(String declared, String official) {
        if (declared == null || declared.isBlank() || official == null || official.isBlank()) {
            return false;
        }
        return !Objects.equals(comparable(declared), comparable(official));
    }

    private static String comparable(String value) {
        String plain = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return plain.replaceAll("[^\\p{Alnum}]", "").toUpperCase(Locale.ROOT);
    }
}
