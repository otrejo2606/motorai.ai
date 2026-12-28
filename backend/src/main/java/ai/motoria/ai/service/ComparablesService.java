package ai.motoria.ai.service;

import ai.motoria.ai.dto.PricingViews;
import ai.motoria.ai.exception.AiErrorCodes;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ListingMarketPort;
import ai.motoria.common.port.MarketListing;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Alternatives shown in the listing detail (add-comparador-precio, design D6): up to N published listings of the same
 * segment and close in price, year and km, with the criteria used. Not an estimate, so nothing is recorded in
 * ai_inference.
 */
@ApplicationScoped
public class ComparablesService {

    @Inject
    ListingMarketPort listingMarketPort;

    @Inject
    PricingSettings settings;

    @Transactional
    public PricingViews.Comparables alternatives(UUID listingId) {
        MarketListing subject = listingMarketPort.findListing(listingId)
                .filter(MarketListing::isPublished)
                .orElseThrow(() -> new NotFoundException(AiErrorCodes.PRICING_LISTING_NOT_FOUND,
                        "The listing does not exist or is not published"));
        ComparableRules rules = new ComparableRules(settings.pricing());
        ComparableRules.Criteria criteria = rules.alternativesCriteria(subject);
        List<MarketListing> candidates = listingMarketPort.search(rules.alternativesQuery(subject, criteria));
        List<PricingViews.ListingCard> items = rules.rankAlternatives(subject, candidates, criteria).stream()
                .map(PricingViewMapper::card)
                .toList();
        PricingViews.Criteria shown = new PricingViews.Criteria(criteria.category(), criteria.bodyType(),
                criteria.currency(), criteria.minPrice(), criteria.maxPrice(), criteria.yearFrom(), criteria.yearTo(),
                criteria.minMileage(), criteria.maxMileage(), criteria.limit(), ComparableRules.VERSION);
        return new PricingViews.Comparables(subject.id(), shown, items);
    }
}
