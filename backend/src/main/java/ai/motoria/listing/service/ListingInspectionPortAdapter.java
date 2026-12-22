package ai.motoria.listing.service;

import ai.motoria.common.port.ListingInspectionPort;
import ai.motoria.common.port.ListingInspectionSnapshot;
import ai.motoria.common.port.ListingPhotoRef;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Implementation of the shared {@link ListingInspectionPort} owned by the listing module (F2 design D10).
 */
@ApplicationScoped
public class ListingInspectionPortAdapter implements ListingInspectionPort {

    @Inject
    ListingRepository listingRepository;

    @Inject
    TrustSealService trustSealService;

    @Override
    @Transactional
    public Optional<ListingInspectionSnapshot> findForInspection(UUID listingId) {
        return listingRepository.findByIdOptional(listingId)
                .map(listing -> new ListingInspectionSnapshot(
                        listing.getId(),
                        listing.getSellerId(),
                        listing.getVehicleId(),
                        listing.getCountryCode(),
                        listing.getStatus().name(),
                        listing.getMileage(),
                        listing.getPhotos().stream()
                                .map(photo -> new ListingPhotoRef(photo.getSlot(), photo.getMediaId()))
                                .toList(),
                        listing.getCategory().name(),
                        listing.getBrand(),
                        listing.getCatalogMakeCode(),
                        listing.getModelYear()));
    }

    /** add-lectura-tive-dekra: the RTV confirmed with the TIVE card replaces the declared one; the seal is re-read. */
    @Override
    @Transactional
    public void recordVerifiedRtv(UUID listingId, boolean current) {
        listingRepository.findByIdOptional(listingId).ifPresent(listing -> {
            listing.recordVerifiedInspection(current);
            listingRepository.flush();
            trustSealService.refresh(listingId);
        });
    }
}
