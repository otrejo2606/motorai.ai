package ai.motoria.ai.service;

import ai.motoria.ai.domain.MaintenancePlan;
import ai.motoria.ai.domain.RunningCost;
import ai.motoria.ai.dto.PricingViews;
import ai.motoria.ai.exception.AiErrorCodes;
import ai.motoria.ai.repository.MaintenancePlanRepository;
import ai.motoria.ai.repository.RunningCostRepository;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.FuelEconomyPort;
import ai.motoria.common.port.ListingMarketPort;
import ai.motoria.common.port.MaintenancePricePort;
import ai.motoria.common.port.MarketListing;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * «Costo de uso estimado» of a published listing (add-costo-de-uso): reference consumption, estimated fuel cost and
 * maintenance by service. Each part has a declared source or is absent; nothing is invented:
 * <ul>
 *   <li>consumption: the row an ADMIN loaded for the model ({@code ai.running_cost}) first; otherwise the reference of
 *   the US EPA matched by levels ({@link FuelEconomyPort});</li>
 *   <li>fuel cost: that consumption, the price the operator configured and the assumed yearly distance
 *   ({@link OwnershipCostSettings}); absent while no price is configured;</li>
 *   <li>maintenance: what the allied workshops publish ({@link MaintenancePricePort}) and the reference plan and yearly
 *   cost an ADMIN loaded.</li>
 * </ul>
 */
@ApplicationScoped
public class OwnershipCostService {

    public static final String SOURCE_ADMIN = "ADMIN";

    @Inject
    ListingMarketPort listingMarketPort;

    @Inject
    RunningCostRepository runningCostRepository;

    @Inject
    MaintenancePlanRepository maintenancePlanRepository;

    @Inject
    FuelEconomyPort fuelEconomyPort;

    @Inject
    MaintenancePricePort maintenancePricePort;

    @Inject
    OwnershipCostSettings settings;

    @Transactional
    public PricingViews.OwnershipCost forListing(UUID listingId) {
        MarketListing listing = listingMarketPort.findPublished(List.of(listingId)).stream().findFirst()
                .orElseThrow(() -> new NotFoundException(AiErrorCodes.PRICING_LISTING_NOT_FOUND,
                        "The listing does not exist or is not published"));
        RunningCost loaded = listing.modelYear() == null ? null
                : runningCostRepository.findFor(listing.countryCode(), listing.brand(), listing.model(),
                listing.modelYear()).orElse(null);
        PricingViews.Consumption consumption = consumption(listing, loaded);
        OwnershipCostCalculator.FuelCost cost = consumption == null ? null
                : OwnershipCostCalculator.fuelCost(listing.fuel(), consumption.combinedKml(),
                consumption.kwhPer100Km(), settings.prices());
        PricingViews.FuelCostEstimate fuelCost = cost == null ? null
                : new PricingViews.FuelCostEstimate(cost.fuel(), cost.pricePerUnit(), cost.unit(), cost.currency(),
                cost.priceDate(), cost.priceSource(), cost.annualKm(), cost.monthly(), cost.yearly());
        return new PricingViews.OwnershipCost(listing.id(), listing.fuel(), consumption, fuelCost,
                maintenance(listing, loaded));
    }

    /**
     * Consumption of a listing: the row of the ADMIN when it has km/L, else the reference of the EPA; null when there
     * is neither. Shared by the listing page and the comparator so both show the same figure.
     *
     * @param loaded the active row of {@code ai.running_cost} that covers the listing, or null
     */
    public PricingViews.Consumption consumption(MarketListing listing, RunningCost loaded) {
        if (loaded != null && loaded.getKmPerLiter() != null) {
            return new PricingViews.Consumption(SOURCE_ADMIN, null, false, null, 1, null, null,
                    loaded.getKmPerLiter(), null, null, OwnershipCostCalculator.litersPer100Km(loaded.getKmPerLiter()),
                    null, loaded.getSourceName(), loaded.getSourceDate());
        }
        if (listing.modelYear() == null) {
            return null;
        }
        return fuelEconomyPort.find(new FuelEconomyPort.Vehicle(listing.brand(), listing.model(),
                        listing.catalogModelCode(), listing.modelYear(), listing.engineDisplacementCc(),
                        listing.fuel(), listing.transmission(), listing.drivetrain()))
                .map(found -> new PricingViews.Consumption(found.source(), found.level(), found.approximate(),
                        found.referenceYear(), found.variants(), found.cityKml(), found.highwayKml(),
                        found.combinedKml(), OwnershipCostCalculator.litersPer100Km(found.cityKml()),
                        OwnershipCostCalculator.litersPer100Km(found.highwayKml()),
                        OwnershipCostCalculator.litersPer100Km(found.combinedKml()), found.kwhPer100Km(), null,
                        null))
                .orElse(null);
    }

    private PricingViews.Maintenance maintenance(MarketListing listing, RunningCost loaded) {
        MaintenancePricePort.Summary summary = maintenancePricePort.summarize(listing.bodyType(), listing.seats());
        List<PricingViews.MaintenanceServicePrice> services = summary.services().stream()
                .map(price -> new PricingViews.MaintenanceServicePrice(price.kind(), price.min(), price.median(),
                        price.max(), price.workshops(), price.currency())).toList();
        PricingViews.YearlyMaintenance yearly = loaded == null || loaded.getMaintenancePerYear() == null ? null
                : new PricingViews.YearlyMaintenance(loaded.getMaintenancePerYear(), loaded.getCurrency(),
                loaded.getSourceName(), loaded.getSourceDate());
        return new PricingViews.Maintenance(summary.vehicleSize(), summary.minWorkshops(), services,
                summary.withheld(), plan(listing, summary.vehicleSize()), yearly);
    }

    /**
     * Reference plan: for each kind of service, the newest line of the model that covers the year; for the kinds the
     * model has no line for, the newest of the segment.
     */
    private List<PricingViews.MaintenancePlanLine> plan(MarketListing listing, String vehicleSize) {
        Map<String, PricingViews.MaintenancePlanLine> byKind = new LinkedHashMap<>();
        for (MaintenancePlan line : maintenancePlanRepository.ofModel(listing.countryCode(), listing.brand(),
                listing.model())) {
            if (line.covers(listing.modelYear())) {
                byKind.putIfAbsent(line.getServiceKind(), planLine(line, "MODEL"));
            }
        }
        for (MaintenancePlan line : maintenancePlanRepository.ofSize(listing.countryCode(), vehicleSize)) {
            if (line.covers(listing.modelYear())) {
                byKind.putIfAbsent(line.getServiceKind(), planLine(line, "SEGMENT"));
            }
        }
        List<PricingViews.MaintenancePlanLine> lines = new ArrayList<>(byKind.values());
        lines.sort(java.util.Comparator.comparing(PricingViews.MaintenancePlanLine::kind));
        return lines;
    }

    private static PricingViews.MaintenancePlanLine planLine(MaintenancePlan line, String scope) {
        return new PricingViews.MaintenancePlanLine(line.getServiceKind(), line.getIntervalKm(),
                line.getIntervalMonths(), line.getCostMin(), line.getCostMax(), line.getCurrency(), scope,
                line.getSourceName(), line.getSourceDate());
    }
}
