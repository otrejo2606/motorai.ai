package ai.motoria.ai.service;

import ai.motoria.ai.domain.RunningCost;
import ai.motoria.ai.dto.PricingViews;
import ai.motoria.ai.exception.AiErrorCodes;
import ai.motoria.ai.repository.RunningCostRepository;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.DamageSummary;
import ai.motoria.common.port.InspectionDamagePort;
import ai.motoria.common.port.ListingMarketPort;
import ai.motoria.common.port.MarketListing;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Side-by-side comparison of 2 to 4 published listings (add-comparador-precio, design D8): technical sheet, equipment,
 * certification and damages of the inspection, price against the fair range, and consumption and maintenance only when
 * an ADMIN loaded them. Insurance (F4) and credit (F6) do not exist yet: their status says so and no figure is given.
 * The portal highlights the rows whose values differ.
 */
@ApplicationScoped
public class ComparisonService {

    public static final int MIN_LISTINGS = 2;
    public static final int MAX_LISTINGS = 4;
    public static final String NOT_AVAILABLE_YET = "NOT_AVAILABLE_YET";

    @Inject
    ListingMarketPort listingMarketPort;

    @Inject
    InspectionDamagePort inspectionDamagePort;

    @Inject
    FairPriceService fairPriceService;

    @Inject
    RunningCostRepository runningCostRepository;

    @Inject
    OwnershipCostService ownershipCostService;

    @Transactional
    public PricingViews.Comparison compare(List<UUID> ids) {
        Set<UUID> distinct = new LinkedHashSet<>();
        if (ids != null) {
            ids.stream().filter(id -> id != null).forEach(distinct::add);
        }
        if (distinct.size() < MIN_LISTINGS || distinct.size() > MAX_LISTINGS) {
            throw new InvalidRequestException(AiErrorCodes.COMPARE_SIZE_INVALID,
                    "Compare between " + MIN_LISTINGS + " and " + MAX_LISTINGS + " different listings");
        }
        List<MarketListing> listings = listingMarketPort.findPublished(new ArrayList<>(distinct));
        if (listings.size() != distinct.size()) {
            throw new NotFoundException(AiErrorCodes.PRICING_LISTING_NOT_FOUND,
                    "A listing does not exist or is not published");
        }
        List<UUID> inspections = listings.stream().map(MarketListing::inspectionId).filter(id -> id != null).toList();
        Map<UUID, DamageSummary> damages = inspections.isEmpty() ? Map.of()
                : inspectionDamagePort.summarize(inspections);
        List<PricingViews.ComparisonColumn> columns = new ArrayList<>();
        for (MarketListing listing : listings) {
            DamageSummary damage = listing.inspectionId() == null ? null
                    : damages.getOrDefault(listing.inspectionId(), DamageSummary.NONE);
            PricingViews.FairPrice fairPrice = PricingViewMapper.fairPrice(fairPriceService.estimate(listing.id()));
            RunningCost runningCost = listing.modelYear() == null ? null
                    : runningCostRepository.findFor(listing.countryCode(), listing.brand(), listing.model(),
                    listing.modelYear()).orElse(null);
            columns.add(new PricingViews.ComparisonColumn(
                    PricingViewMapper.card(listing),
                    listing.drivetrain(),
                    listing.doors(),
                    listing.seats(),
                    listing.engineDisplacementCc(),
                    listing.origin(),
                    listing.condition(),
                    listing.taxPaid(),
                    listing.inspectionCurrent(),
                    listing.negotiable(),
                    listing.features(),
                    PricingViewMapper.damages(damage),
                    fairPrice,
                    PricingViewMapper.runningCostData(runningCost,
                            ownershipCostService.consumption(listing, runningCost)),
                    NOT_AVAILABLE_YET,
                    NOT_AVAILABLE_YET));
        }
        return new PricingViews.Comparison(columns);
    }
}
