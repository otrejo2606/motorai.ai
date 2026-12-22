package ai.motoria.highend.service;

import ai.motoria.common.port.ListingContactGatePort;
import ai.motoria.highend.domain.ListingSegment;
import ai.motoria.highend.repository.ListingSegmentRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.UUID;

/** «Solo compradores verificados» closes the public WhatsApp exit of the listing (add-gama-alta-coleccion). */
@ApplicationScoped
public class ListingContactGateAdapter implements ListingContactGatePort {

    @Inject
    ListingSegmentRepository segments;

    @Override
    @Transactional
    public boolean verifiedBuyersOnly(UUID listingId) {
        return segments.findByIdOptional(listingId).map(ListingSegment::effectiveVerifiedBuyersOnly).orElse(false);
    }
}
