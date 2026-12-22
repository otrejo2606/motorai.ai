package ai.motoria.listing.service;

import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.ListingSaleSnapshot;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Implementation of the shared {@link ListingSalePort} owned by the listing module (add-citas-y-compraventa, design
 * D1). Read only: the appointment and notary modules never write listings.
 */
@ApplicationScoped
public class ListingSalePortAdapter implements ListingSalePort {

    @Inject
    ListingRepository listingRepository;

    @Override
    @Transactional
    public Optional<ListingSaleSnapshot> findSale(UUID listingId) {
        if (listingId == null) {
            return Optional.empty();
        }
        return listingRepository.findByIdOptional(listingId).map(ListingSalePortAdapter::toSnapshot);
    }

    @Override
    @Transactional
    public boolean sellsVehicle(UUID vehicleId, UUID userId) {
        if (vehicleId == null || userId == null) {
            return false;
        }
        return !listingRepository.listActiveBySellerAndVehicle(userId, vehicleId).isEmpty();
    }

    @Override
    @Transactional
    public boolean sellsVehicleBeyondDraft(UUID vehicleId, UUID userId) {
        if (vehicleId == null || userId == null) {
            return false;
        }
        return listingRepository.countBeyondDraftBySellerAndVehicle(userId, vehicleId) > 0;
    }

    static ListingSaleSnapshot toSnapshot(Listing listing) {
        return new ListingSaleSnapshot(
                listing.getId(),
                listing.getSellerId(),
                listing.getVehicleId(),
                listing.getCountryCode(),
                listing.getStatus(),
                listing.getTitle(),
                listing.getBrand(),
                listing.getModel(),
                listing.getModelYear(),
                listing.getPrice(),
                listing.getCurrency(),
                listing.isIncludesNotarialTransfer(),
                listing.getTransferCostPayer(),
                listing.isPriceOnRequest());
    }
}
