package ai.motoria.listing.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.port.ListingCodePort;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.SellerKind;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** {@link ListingCodePort} over the listings (add-plan-maestro-comercial D1). */
@ApplicationScoped
public class ListingCodePortAdapter implements ListingCodePort {

    @Inject
    ListingRepository listingRepository;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Override
    @Transactional
    public Optional<ListingRef> findByCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        String normalized = code.strip().toUpperCase(Locale.ROOT);
        if (!ListingCodePort.isListingCode(normalized)) {
            return Optional.empty();
        }
        return listingRepository.find("publicCode", normalized).firstResultOptional().map(this::toRef);
    }

    @Override
    @Transactional
    public Optional<ListingRef> findById(UUID listingId) {
        return listingId == null ? Optional.empty() : listingRepository.findByIdOptional(listingId).map(this::toRef);
    }

    private ListingRef toRef(Listing listing) {
        String plate = vehicleRegistryPort.findVehicle(listing.getVehicleId()).map(VehicleSnapshot::plate).orElse(null);
        return new ListingRef(listing.getId(), listing.getPublicCode(), listing.displayName(), plate,
                listing.getStatus() == ListingStatus.PUBLISHED, listing.getPlateLastDigit(), listing.getSellerId(),
                listing.getSellerKind() == SellerKind.DEALER);
    }
}
