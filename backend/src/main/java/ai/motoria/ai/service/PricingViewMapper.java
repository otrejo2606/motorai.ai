package ai.motoria.ai.service;

import ai.motoria.ai.domain.AiInference;
import ai.motoria.ai.domain.ReferencePrice;
import ai.motoria.ai.domain.MaintenancePlan;
import ai.motoria.ai.domain.RunningCost;
import ai.motoria.ai.dto.PricingViews;
import ai.motoria.common.port.DamageSummary;
import ai.motoria.common.port.MarketListing;

import java.util.List;

/**
 * Plain mapping from the model and the entities to the responses of add-comparador-precio. No logic beyond copying.
 */
public final class PricingViewMapper {

    private PricingViewMapper() {
    }

    public static PricingViews.FairPrice fairPrice(FairPriceResult result) {
        FairPriceEstimate estimate = result.estimate();
        List<PricingViews.Factor> factors = estimate.factors().stream()
                .map(factor -> new PricingViews.Factor(factor.code().name(), factor.impact(), factor.subjectValue(),
                        factor.marketValue(), factor.count()))
                .toList();
        return new PricingViews.FairPrice(
                result.listingId(),
                result.inferenceId(),
                estimate.status().name(),
                estimate.currency(),
                estimate.price(),
                estimate.low(),
                estimate.center(),
                estimate.high(),
                estimate.confidence(),
                estimate.confidenceLevel().name(),
                estimate.position() == null ? null : estimate.position().name(),
                estimate.deviation(),
                estimate.ownComparables(),
                estimate.soldComparables(),
                estimate.referenceCount(),
                estimate.referenceWeight(),
                result.minComparables(),
                factors,
                FairPriceModel.VERSION,
                result.computedAt());
    }

    public static PricingViews.ListingCard card(MarketListing listing) {
        return new PricingViews.ListingCard(
                listing.id(),
                listing.status(),
                listing.title(),
                listing.brand(),
                listing.model(),
                listing.modelYear(),
                listing.mileage(),
                listing.price(),
                listing.currency(),
                listing.bodyType(),
                listing.fuel(),
                listing.transmission(),
                listing.province(),
                listing.trustLevel(),
                listing.certificationLevel(),
                listing.coverPhotoUrl(),
                listing.sponsored());
    }

    public static PricingViews.Damages damages(DamageSummary summary) {
        if (summary == null) {
            return null;
        }
        return new PricingViews.Damages(summary.minor(), summary.moderate(), summary.severe(), summary.structural(),
                summary.total());
    }

    /**
     * Row of the comparator: the yearly maintenance and its source come from the ADMIN row; the consumption is the one
     * the listing shows in its own page (ADMIN first, EPA reference otherwise). Null when there is neither.
     */
    public static PricingViews.RunningCostData runningCostData(RunningCost cost,
                                                               PricingViews.Consumption consumption) {
        if (cost == null && consumption == null) {
            return null;
        }
        return new PricingViews.RunningCostData(
                consumption == null ? null : consumption.combinedKml(),
                cost == null ? null : cost.getMaintenancePerYear(),
                cost == null ? null : cost.getCurrency(),
                cost == null ? null : cost.getSourceName(),
                cost == null ? null : cost.getSourceDate(),
                consumption == null ? null : consumption.source(),
                consumption != null && consumption.approximate());
    }

    public static PricingViews.MaintenancePlanView maintenancePlan(MaintenancePlan plan) {
        return new PricingViews.MaintenancePlanView(plan.getId(), plan.getCountryCode(), plan.getBrand(),
                plan.getModel(), plan.getVehicleSize(), plan.getYearFrom(), plan.getYearTo(), plan.getServiceKind(),
                plan.getIntervalKm(), plan.getIntervalMonths(), plan.getCostMin(), plan.getCostMax(),
                plan.getCurrency(), plan.getSourceName(), plan.getSourceDate(), plan.getNotes(), plan.isActive(),
                plan.getCreatedAt(), plan.getCreatedBy(), plan.getDeactivatedAt(), plan.getDeactivatedBy());
    }

    public static PricingViews.ReferencePriceView referencePrice(ReferencePrice reference) {
        return new PricingViews.ReferencePriceView(
                reference.getId(),
                reference.getCountryCode(),
                reference.getBrand(),
                reference.getModel(),
                reference.getModelYear(),
                reference.getVersionLabel(),
                reference.getMileageMin(),
                reference.getMileageMax(),
                reference.getPrice(),
                reference.getCurrency(),
                reference.getSourceName(),
                reference.getSourceDate(),
                reference.getValidFrom(),
                reference.getValidUntil(),
                reference.getNotes(),
                reference.isActive(),
                reference.getCreatedAt(),
                reference.getCreatedBy(),
                reference.getDeactivatedAt(),
                reference.getDeactivatedBy(),
                reference.getCatalogModelCode(),
                reference.getCatalogVersionCode());
    }

    public static PricingViews.RunningCostView runningCost(RunningCost cost) {
        return new PricingViews.RunningCostView(
                cost.getId(),
                cost.getCountryCode(),
                cost.getBrand(),
                cost.getModel(),
                cost.getYearFrom(),
                cost.getYearTo(),
                cost.getKmPerLiter(),
                cost.getMaintenancePerYear(),
                cost.getCurrency(),
                cost.getSourceName(),
                cost.getSourceDate(),
                cost.getNotes(),
                cost.isActive(),
                cost.getCreatedAt(),
                cost.getCreatedBy(),
                cost.getDeactivatedAt(),
                cost.getDeactivatedBy());
    }

    public static PricingViews.InferenceSummary inferenceSummary(AiInference inference) {
        return new PricingViews.InferenceSummary(
                inference.getId(),
                inference.getUseCase().name(),
                inference.getStatus().name(),
                inference.getProvider(),
                inference.getModel(),
                inference.getPromptVersion(),
                inference.getSubjectRef(),
                inference.getConfidence(),
                inference.getErrorCode(),
                inference.getCreatedAt(),
                inference.getCreatedBy());
    }

    public static PricingViews.InferenceDetail inferenceDetail(AiInference inference) {
        return new PricingViews.InferenceDetail(
                inference.getId(),
                inference.getUseCase().name(),
                inference.getStatus().name(),
                inference.getProvider(),
                inference.getModel(),
                inference.getPromptVersion(),
                inference.getSubjectRef(),
                inference.getInputRefs(),
                inference.getOutputJson(),
                inference.getConfidence(),
                inference.getExplanation(),
                inference.getErrorCode(),
                inference.getLatencyMs(),
                inference.getInputTokens(),
                inference.getOutputTokens(),
                inference.getCostUsd(),
                inference.getCreatedAt(),
                inference.getCreatedBy());
    }
}
