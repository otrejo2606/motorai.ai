package ai.motoria.listing.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.PaidServicePort;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.event.ListingEventProducer;
import ai.motoria.listing.repository.ListingRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.UUID;

/**
 * Payment of the publication (add-publicacion-pagada): paid, the listing goes to review and the registry check is
 * queued (the registry is queried only now, never before the payment); unpaid, the seller can pay again.
 */
@ApplicationScoped
public class ListingPublicationPayments implements PaidServicePort {

    @Inject
    ListingRepository listingRepository;

    @Inject
    ListingEventProducer listingEventProducer;

    @Override
    public ChargePurpose purpose() {
        return ChargePurpose.LISTING_PUBLICATION;
    }

    @Override
    public boolean onPaid(UUID referenceId, UUID chargeId) {
        Listing listing = listingRepository.findByIdOptional(referenceId, LockModeType.PESSIMISTIC_WRITE).orElse(null);
        if (listing == null) {
            return false;
        }
        boolean wasPaid = listing.isPublicationPaid();
        boolean accepted = listing.publicationPaid(chargeId, Instant.now());
        if (accepted && !wasPaid) {
            listingEventProducer.listingUpdated(listing);
            Log.infov("listing.publication.paid listing={0}", referenceId);
        }
        return accepted;
    }

    @Override
    public void onUnpaid(UUID referenceId, UUID chargeId) {
        listingRepository.findByIdOptional(referenceId, LockModeType.PESSIMISTIC_WRITE)
                .ifPresent(listing -> listing.publicationUnpaid(chargeId));
    }
}
