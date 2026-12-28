package ai.motoria.ai.service;

import ai.motoria.ai.domain.BuyerUsage;
import ai.motoria.ai.domain.ConfidenceLevel;
import ai.motoria.ai.domain.RecommendationReason;
import ai.motoria.common.port.DamageSummary;
import ai.motoria.common.port.MarketListing;
import ai.motoria.common.port.MarketQuery;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Rules of the buyer assistant (add-comparador-precio, design D7). Pure and deterministic. The rules alone decide which
 * listings are recommended, in which order and with which reasons; the language model only words them afterwards.
 * <p>
 * Score: the sum of the weight of each reason in favour minus the weight of each reason against; a reason tied to a
 * priority of the buyer is multiplied by {@code priorityBoost}, a price reason of a low confidence estimate counts half
 * and the certification counts more the higher its level. Order: score, then lower price, then id. Paid or featured
 * placement ({@link MarketListing#sponsored()}) is never read here: a sponsored listing can only be labelled, never
 * lifted (rule written in design D7 and checked by RecommendationRulesTest).
 */
public final class RecommendationRules {

    public static final String VERSION = "recommendation-rules-v1";

    private static final Set<String> EFFICIENT_FUELS = Set.of("HYBRID", "PLUG_IN_HYBRID", "ELECTRIC");
    private static final Set<String> FOUR_BY_FOUR = Set.of("AWD", "FOUR_WD", "FOUR_WD_NO_LOW");

    private final RecommendationParameters parameters;

    public RecommendationRules(RecommendationParameters parameters) {
        this.parameters = Objects.requireNonNull(parameters);
    }

    /**
     * Published listings inside the budget and the hard preferences of the buyer, newest first, at most the pool.
     */
    public MarketQuery candidateQuery(BuyerProfile buyer, String countryCode) {
        return new MarketQuery(countryCode, buyer.currency(), null, null, null, null, buyer.bodyTypes(), buyer.fuels(),
                buyer.transmissions(), buyer.budgetMin(), buyer.budgetMax(), buyer.minYear(), null, null,
                buyer.maxMileage(), null, false, parameters.candidatePool());
    }

    /**
     * @param estimates   fair price by listing id (missing or without range gives NO_FAIR_PRICE)
     * @param damages     damages by inspection id (only listings with a valid certificate)
     * @param currentYear year used to compute the age of each vehicle
     */
    public List<RankedRecommendation> rank(BuyerProfile buyer, List<MarketListing> candidates,
                                           Map<UUID, FairPriceEstimate> estimates, Map<UUID, DamageSummary> damages,
                                           int currentYear) {
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        List<Scored> scored = new ArrayList<>();
        for (MarketListing candidate : candidates) {
            if (candidate == null || !candidate.isPublished() || candidate.price() == null) {
                continue;
            }
            if (buyer.currency() != null && !buyer.currency().equals(candidate.currency())) {
                continue;
            }
            if (buyer.budgetMax() != null && candidate.price().compareTo(buyer.budgetMax()) > 0) {
                continue;
            }
            FairPriceEstimate estimate = estimates == null ? null : estimates.get(candidate.id());
            DamageSummary damage = candidate.inspectionId() == null || damages == null ? null
                    : damages.get(candidate.inspectionId());
            Map<RecommendationReason, Double> contributions = contributions(buyer, candidate, estimate, damage,
                    currentYear);
            double score = contributions.values().stream().mapToDouble(Double::doubleValue).sum();
            scored.add(new Scored(candidate, estimate, score, contributions));
        }
        scored.sort(Comparator.comparingDouble(Scored::score).reversed()
                .thenComparing(item -> item.listing().price())
                .thenComparing(item -> item.listing().id()));
        List<RankedRecommendation> ranked = new ArrayList<>();
        int limit = Math.max(0, parameters.limit());
        for (int index = 0; index < scored.size() && index < limit; index++) {
            Scored item = scored.get(index);
            ranked.add(new RankedRecommendation(index + 1, item.listing(), item.estimate(), round(item.score()),
                    reasons(item.contributions(), true), reasons(item.contributions(), false)));
        }
        return ranked;
    }

    private record Scored(MarketListing listing, FairPriceEstimate estimate, double score,
                          Map<RecommendationReason, Double> contributions) {
    }

    /**
     * Signed contribution of each reason that applies (positive in favour, negative against).
     */
    Map<RecommendationReason, Double> contributions(BuyerProfile buyer, MarketListing listing,
                                                    FairPriceEstimate estimate, DamageSummary damage,
                                                    int currentYear) {
        Map<RecommendationReason, Double> result = new EnumMap<>(RecommendationReason.class);
        // Price against the fair range.
        if (estimate == null || !estimate.status().hasRange() || estimate.position() == null) {
            add(result, buyer, RecommendationReason.NO_FAIR_PRICE, 0.0);
        } else {
            double confidence = estimate.confidenceLevel() == ConfidenceLevel.LOW ? 0.5 : 1.0;
            switch (estimate.position()) {
                case BELOW -> add(result, buyer, RecommendationReason.PRICE_BELOW_RANGE,
                        parameters.weightPriceBelow() * confidence);
                case WITHIN -> add(result, buyer, RecommendationReason.PRICE_WITHIN_RANGE,
                        parameters.weightPriceWithin() * confidence);
                case ABOVE -> add(result, buyer, RecommendationReason.PRICE_ABOVE_RANGE,
                        parameters.weightPriceAbove() * confidence);
            }
        }
        // Inspection and registry.
        if (listing.certificationLevel() != null) {
            double level = (1.0 + Math.max(0, Math.min(3, listing.certificationRank()))) / 4.0;
            add(result, buyer, RecommendationReason.CERTIFIED, parameters.weightCertified() * level);
        } else {
            add(result, buyer, RecommendationReason.NOT_INSPECTED, parameters.weightNotInspected());
        }
        if ("REGISTRY_VERIFIED".equals(listing.trustLevel())) {
            add(result, buyer, RecommendationReason.REGISTRY_VERIFIED, parameters.weightRegistryVerified());
        }
        if (damage != null) {
            if (damage.total() == 0) {
                add(result, buyer, RecommendationReason.NO_DAMAGES_REPORTED, parameters.weightNoDamages());
            } else if (damage.moderate() + damage.severe() + damage.structural() > 0) {
                add(result, buyer, RecommendationReason.DAMAGES_REPORTED, parameters.weightDamages());
            }
        }
        // Age and mileage.
        if (listing.modelYear() != null) {
            int age = Math.max(0, currentYear - listing.modelYear());
            if (age <= parameters.recentYears()) {
                add(result, buyer, RecommendationReason.RECENT_YEAR, parameters.weightRecentYear());
            } else if (age >= parameters.oldYears()) {
                add(result, buyer, RecommendationReason.OLD_YEAR, parameters.weightOldYear());
            }
            if (listing.mileage() != null) {
                double perYear = listing.mileage() / (double) Math.max(1, age);
                if (perYear <= parameters.lowMileagePerYear()) {
                    add(result, buyer, RecommendationReason.LOW_MILEAGE, parameters.weightLowMileage());
                } else if (perYear > parameters.highMileagePerYear()) {
                    add(result, buyer, RecommendationReason.HIGH_MILEAGE, parameters.weightHighMileage());
                }
            }
        }
        // Budget.
        if (buyer.budgetMax() != null && listing.price() != null && listing.price().doubleValue()
                <= buyer.budgetMax().doubleValue() * parameters.budgetHeadroom()) {
            add(result, buyer, RecommendationReason.BUDGET_HEADROOM, parameters.weightBudgetHeadroom());
        }
        // Use.
        UsageFit fit = usageFit(buyer.usage(), listing);
        if (fit == UsageFit.MATCH) {
            add(result, buyer, RecommendationReason.USAGE_MATCH, parameters.weightUsageMatch());
        } else if (fit == UsageFit.MISMATCH) {
            add(result, buyer, RecommendationReason.USAGE_MISMATCH, parameters.weightUsageMismatch());
        }
        // Wanted equipment.
        if (!buyer.features().isEmpty()) {
            long matched = buyer.features().stream().filter(listing.features()::contains).count();
            if (matched > 0) {
                add(result, buyer, RecommendationReason.EQUIPMENT_MATCH,
                        parameters.weightEquipmentMatch() * matched / buyer.features().size());
            }
            if (matched < buyer.features().size()) {
                add(result, buyer, RecommendationReason.MISSING_FEATURES,
                        parameters.weightMissingFeatures() * (buyer.features().size() - matched)
                                / buyer.features().size());
            }
        }
        if (listing.fuel() != null && EFFICIENT_FUELS.contains(listing.fuel())) {
            add(result, buyer, RecommendationReason.FUEL_EFFICIENT, parameters.weightFuelEfficient());
        }
        return result;
    }

    enum UsageFit {
        MATCH,
        MISMATCH,
        UNKNOWN
    }

    static UsageFit usageFit(BuyerUsage usage, MarketListing listing) {
        if (usage == null) {
            return UsageFit.UNKNOWN;
        }
        String body = listing.bodyType();
        return switch (usage) {
            case CITY -> {
                if ((listing.fuel() != null && EFFICIENT_FUELS.contains(listing.fuel()))
                        || in(body, "HATCHBACK", "SEDAN", "CROSSOVER", "SCOOTER", "NAKED")) {
                    yield UsageFit.MATCH;
                }
                yield in(body, "TRUCK", "MICROBUS", "QUAD", "UTV", "ENDURO", "MOTORHOME", "CARAVAN")
                        ? UsageFit.MISMATCH : UsageFit.UNKNOWN;
            }
            case HIGHWAY -> {
                // add-casas-rodantes: a motorhome or a camper van is made for the road trip.
                if (in(body, "SEDAN", "SUV", "CROSSOVER", "WAGON", "MOTORHOME", "CAMPER_VAN")) {
                    yield UsageFit.MATCH;
                }
                yield in(body, "MOTORCYCLE", "TRUCK", "MICROBUS", "SCOOTER", "ENDURO", "QUAD", "UTV")
                        ? UsageFit.MISMATCH : UsageFit.UNKNOWN;
            }
            case MIXED -> in(body, "SEDAN", "HATCHBACK", "SUV", "CROSSOVER", "WAGON")
                    ? UsageFit.MATCH : UsageFit.UNKNOWN;
            case FAMILY -> {
                Integer seats = listing.seats();
                if ((seats != null && seats >= 7)
                        || (seats != null && seats >= 5 && in(body, "SUV", "MINIVAN", "WAGON", "CROSSOVER", "VAN", "SEDAN"))) {
                    yield UsageFit.MATCH;
                }
                yield (seats != null && seats < 5) || in(body, "COUPE", "CONVERTIBLE") || twoOrFourWheeler(body)
                        ? UsageFit.MISMATCH : UsageFit.UNKNOWN;
            }
            case WORK_CARGO -> {
                if (in(body, "PICKUP", "VAN", "TRUCK")
                        || (listing.usage() != null && !"PRIVATE".equals(listing.usage()))) {
                    yield UsageFit.MATCH;
                }
                yield in(body, "COUPE", "CONVERTIBLE", "HATCHBACK", "SEDAN") || twoOrFourWheeler(body)
                        || recreationalVehicle(body) ? UsageFit.MISMATCH : UsageFit.UNKNOWN;
            }
            case OFFROAD -> {
                String drivetrain = listing.drivetrain();
                if (drivetrain == null) {
                    yield UsageFit.UNKNOWN;
                }
                yield FOUR_BY_FOUR.contains(drivetrain) ? UsageFit.MATCH : UsageFit.MISMATCH;
            }
        };
    }

    private void add(Map<RecommendationReason, Double> result, BuyerProfile buyer, RecommendationReason reason,
                     double weight) {
        double boost = reason.priority() != null && buyer.priorities().contains(reason.priority())
                ? parameters.priorityBoost() : 1.0;
        double value = weight * boost;
        result.put(reason, reason.isFavourable() ? value : -value);
    }

    /** Reasons in favour (or against) from the largest contribution to the smallest; ties by catalog order. */
    private static List<RecommendationReason> reasons(Map<RecommendationReason, Double> contributions,
                                                      boolean favourable) {
        return contributions.entrySet().stream()
                .filter(entry -> entry.getKey().isFavourable() == favourable)
                .sorted(Comparator.comparingDouble((Map.Entry<RecommendationReason, Double> entry) ->
                                Math.abs(entry.getValue())).reversed()
                        .thenComparing(entry -> entry.getKey().ordinal()))
                .map(Map.Entry::getKey)
                .toList();
    }

    private static boolean in(String value, String... options) {
        if (value == null) {
            return false;
        }
        for (String option : options) {
            if (option.equals(value)) {
                return true;
            }
        }
        return false;
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    /** RVs (add-casas-rodantes): never a work or cargo vehicle. */
    static boolean recreationalVehicle(String body) {
        return in(body, "MOTORHOME", "CAMPER_VAN", "CARAVAN");
    }

    /** Motorcycles and ATVs (add-motos-cuadraciclos): never a family or cargo vehicle. */
    static boolean twoOrFourWheeler(String body) {
        return in(body, "MOTORCYCLE", "SCOOTER", "NAKED", "SPORT_BIKE", "TOURING", "CRUISER", "DUAL_SPORT", "ENDURO",
                "QUAD", "UTV");
    }
}
