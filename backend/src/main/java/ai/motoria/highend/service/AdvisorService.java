package ai.motoria.highend.service;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ListingSegmentPort;
import ai.motoria.highend.domain.AdvisorRequest;
import ai.motoria.highend.domain.AdvisorRequestStatus;
import ai.motoria.highend.domain.ListingSegment;
import ai.motoria.highend.dto.HighEndRequests;
import ai.motoria.highend.dto.HighEndViews;
import ai.motoria.highend.exception.HighEndErrorCodes;
import ai.motoria.highend.repository.AdvisorRequestRepository;
import ai.motoria.highend.repository.ListingSegmentRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * «Hablar con asesor», «Solicitar precio» and the seller's WhatsApp of a premium listing (add-gama-alta-coleccion).
 * With «Solo compradores verificados» every contact needs a verified identity; the advisor's tray is in the backoffice,
 * where the advisor registers the buyer in the seller's assisted sale when there is one.
 */
@ApplicationScoped
public class AdvisorService {

    @Inject
    AdvisorRequestRepository requests;

    @Inject
    ListingSegmentRepository segments;

    @Inject
    ListingSegmentPort listings;

    @Inject
    BuyerGuard buyerGuard;

    @Inject
    HighEndNotifier notifier;

    @Transactional
    public HighEndViews.AdvisorRequest ask(UUID buyerId, UUID listingId, HighEndRequests.Ask request) {
        ListingSegmentPort.Facts facts = publishedFacts(listingId);
        if (facts.sellerId().equals(buyerId)) {
            throw new BusinessRuleException(HighEndErrorCodes.HIGH_END_OWN_LISTING, "It is your own listing");
        }
        ListingSegment segment = segments.findByIdOptional(listingId).filter(ListingSegment::premium)
                .orElseThrow(() -> new BusinessRuleException(HighEndErrorCodes.HIGH_END_NOT_PREMIUM,
                        "The listing is not in «Gama alta y colección»"));
        if (segment.effectiveVerifiedBuyersOnly()) {
            buyerGuard.requireVerified(buyerId);
        }
        if (requests.hasOpen(listingId, buyerId)) {
            throw new InvalidStateException(HighEndErrorCodes.HIGH_END_REQUEST_ALREADY_OPEN,
                    "An advisor will contact you soon");
        }
        AdvisorRequest advisorRequest = AdvisorRequest.open(listingId, buyerId, request.kind(), request.message());
        requests.persist(advisorRequest);
        Log.infov("high_end.advisor.requested listing={0} kind={1}", listingId, request.kind());
        notifier.advisorRequested(advisorRequest, Optional.of(facts));
        return toView(advisorRequest, Optional.of(facts));
    }

    /** The seller's WhatsApp for a buyer: with «Solo compradores verificados» the identity is checked first. */
    @Transactional
    public HighEndViews.ContactUrl contact(UUID buyerId, UUID listingId) {
        publishedFacts(listingId);
        boolean verifiedOnly = segments.findByIdOptional(listingId).map(ListingSegment::effectiveVerifiedBuyersOnly)
                .orElse(false);
        if (verifiedOnly) {
            buyerGuard.requireVerified(buyerId);
        }
        return new HighEndViews.ContactUrl(listings.sellerWhatsappUrl(listingId));
    }

    @Transactional
    public PageResponse<HighEndViews.AdvisorRequest> search(AdvisorRequestStatus status, int page, int size) {
        PanacheQuery<AdvisorRequest> query = requests.search(status, page, size);
        return new PageResponse<>(query.list().stream()
                .map(found -> toView(found, listings.facts(found.getListingId()))).toList(), page, size, query.count());
    }

    @Transactional
    public HighEndViews.AdvisorRequest handle(UUID requestId, HighEndRequests.HandleRequest request, String subject) {
        AdvisorRequest advisorRequest = requests.findByIdOptional(requestId).orElseThrow(() ->
                new NotFoundException(HighEndErrorCodes.HIGH_END_NOT_FOUND, "Request not found"));
        advisorRequest.handle(request.status(), request.note(), subject, Instant.now());
        return toView(advisorRequest, listings.facts(advisorRequest.getListingId()));
    }

    ListingSegmentPort.Facts publishedFacts(UUID listingId) {
        ListingSegmentPort.Facts facts = listings.facts(listingId).orElseThrow(SegmentService::listingNotFound);
        if (!facts.published()) {
            throw new BusinessRuleException(HighEndErrorCodes.HIGH_END_LISTING_NOT_PUBLISHED,
                    "The listing is not published");
        }
        return facts;
    }

    static HighEndViews.AdvisorRequest toView(AdvisorRequest request, Optional<ListingSegmentPort.Facts> facts) {
        return new HighEndViews.AdvisorRequest(request.getId(), request.getListingId(),
                facts.map(ListingSegmentPort.Facts::displayName).orElse(null),
                facts.map(ListingSegmentPort.Facts::publicCode).orElse(null), request.getBuyerId(), request.getKind(),
                request.getMessage(), request.getStatus(), request.getHandledNote(), request.getHandledBy(),
                request.getHandledAt(), request.getCreatedAt());
    }
}
