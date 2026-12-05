package ai.motoria.ai.service;

import ai.motoria.ai.domain.AiInference;
import ai.motoria.ai.domain.AiUseCase;
import ai.motoria.ai.domain.BuyerPriority;
import ai.motoria.ai.domain.RecommendationReason;
import ai.motoria.ai.dto.PricingRequests;
import ai.motoria.ai.dto.PricingViews;
import ai.motoria.ai.exception.AiErrorCodes;
import ai.motoria.ai.exception.LlmUnavailableException;
import ai.motoria.ai.integration.LlmPort;
import ai.motoria.ai.integration.LlmRequest;
import ai.motoria.ai.integration.LlmResponse;
import ai.motoria.ai.integration.StubLlmAdapter;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.DamageSummary;
import ai.motoria.common.port.InspectionDamagePort;
import ai.motoria.common.port.ListingMarketPort;
import ai.motoria.common.port.MarketListing;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Use case BUYER_RECOMMENDATION, hybrid (add-comparador-precio, design D7). {@link RecommendationRules} decide which
 * listings, in which order and with which reasons. Then the language model (through the existing {@link LlmPort}) only
 * words the explanation from those reasons; its answer goes through {@link RecommendationExplanationValidator} and is
 * discarded when it changes the order, adds numbers, names another listing or talks about sponsorship. With the stub,
 * without configuration, on failure or on an invalid answer the fixed texts of {@link RecommendationTemplates} are used.
 * Every recommendation is recorded in ai_inference with its inputs by reference, the rules version, the output and the
 * explanation exactly as delivered.
 */
@ApplicationScoped
public class RecommendationService {

    public static final String SOURCE_MODEL = "MODEL";
    public static final String SOURCE_TEMPLATE = "TEMPLATE";
    static final String ITEM_SEPARATOR = " | ";

    @Inject
    ListingMarketPort listingMarketPort;

    @Inject
    InspectionDamagePort inspectionDamagePort;

    @Inject
    FairPriceService fairPriceService;

    @Inject
    PricingSettings settings;

    @Inject
    LlmPort llmPort;

    @Inject
    AiInferenceRecorder recorder;

    @Inject
    AiCostCalculator costCalculator;

    @Inject
    ObjectMapper objectMapper;

    @ConfigProperty(name = "motoria.ai.provider", defaultValue = "stub")
    String provider;

    @ConfigProperty(name = "motoria.recommendation.llm-enabled", defaultValue = "true")
    boolean llmEnabled;

    @ConfigProperty(name = "motoria.recommendation.max-output-tokens", defaultValue = "1200")
    int maxOutputTokens;

    @ConfigProperty(name = "motoria.listing.default-currency", defaultValue = "CRC")
    String defaultCurrency;

    /**
     * Not transactional on purpose (design D7): the language model is never called with a transaction open, and every
     * collaborator (market search, damages, fair price, recorder) runs its own.
     */
    public PricingViews.Recommendation recommend(PricingRequests.Recommend request) {
        long start = System.nanoTime();
        BuyerProfile buyer = profile(request);
        RecommendationRules rules = new RecommendationRules(settings.recommendation());
        List<MarketListing> candidates = listingMarketPort.search(rules.candidateQuery(buyer, settings.country()));

        Map<UUID, FairPriceResult> prices = new HashMap<>();
        Map<UUID, FairPriceEstimate> estimates = new HashMap<>();
        for (MarketListing candidate : candidates) {
            try {
                FairPriceResult result = fairPriceService.estimate(candidate.id());
                prices.put(candidate.id(), result);
                estimates.put(candidate.id(), result.estimate());
            } catch (NotFoundException exception) {
                // Unpublished in the meantime: it stays without fair price and the rules say so.
            }
        }
        Set<UUID> inspections = new HashSet<>();
        candidates.stream().map(MarketListing::inspectionId).filter(id -> id != null).forEach(inspections::add);
        Map<UUID, DamageSummary> damages = inspections.isEmpty() ? Map.of()
                : inspectionDamagePort.summarize(inspections);
        List<RankedRecommendation> ranked = rules.rank(buyer, candidates, estimates, damages,
                LocalDate.now(FairPriceService.ZONE).getYear());

        Wording wording = word(buyer, ranked);
        List<PricingViews.RecommendedItem> items = new ArrayList<>();
        for (int index = 0; index < ranked.size(); index++) {
            RankedRecommendation recommendation = ranked.get(index);
            FairPriceEstimate estimate = recommendation.fairPrice();
            boolean range = estimate != null && estimate.status().hasRange();
            items.add(new PricingViews.RecommendedItem(
                    recommendation.rank(),
                    PricingViewMapper.card(recommendation.listing()),
                    recommendation.pros().stream().map(Enum::name).toList(),
                    recommendation.cons().stream().map(Enum::name).toList(),
                    wording.texts().get(index),
                    range && estimate.position() != null ? estimate.position().name() : null,
                    estimate == null ? null : estimate.confidenceLevel().name(),
                    range ? estimate.low() : null,
                    range ? estimate.high() : null,
                    recommendation.sponsored()));
        }

        AiInference inference = AiInference.start(AiUseCase.BUYER_RECOMMENDATION,
                wording.response() == null ? FairPriceService.PROVIDER : wording.response().provider(),
                wording.response() == null ? RecommendationRules.VERSION
                        : RecommendationRules.VERSION + "+" + wording.response().model(),
                AiPrompts.RECOMMENDATION_PROMPT_VERSION, null, inputRefs(request, buyer, candidates, prices), null);
        LlmResponse response = wording.response();
        inference.succeed(output(ranked, wording, prices), meanConfidence(ranked), delivered(wording),
                (System.nanoTime() - start) / 1_000_000L,
                response == null ? null : response.inputTokens(),
                response == null ? null : response.outputTokens(),
                response == null ? null : costCalculator.cost(response.inputTokens(), response.outputTokens()));
        recorder.save(inference);
        return new PricingViews.Recommendation(inference.getId(), wording.source(), wording.summary(), items,
                candidates.size(), RecommendationRules.VERSION);
    }

    BuyerProfile profile(PricingRequests.Recommend request) {
        if (request.budgetMin() != null && request.budgetMin().compareTo(request.budgetMax()) > 0) {
            throw new InvalidRequestException(AiErrorCodes.RECOMMENDATION_CRITERIA_INVALID,
                    "The lowest budget is above the highest");
        }
        Set<BuyerPriority> priorities = request.priorities() == null ? Set.of() : Set.copyOf(request.priorities());
        String currency = request.currency() == null || request.currency().isBlank() ? defaultCurrency
                : request.currency();
        return new BuyerProfile(request.budgetMax(), request.budgetMin(), currency, request.usage(), priorities,
                request.bodyTypes(), request.fuels(), request.transmissions(), request.features(), request.minYear(),
                request.maxMileage(), request.language());
    }

    /**
     * Texts of the recommendation: the model's when it is configured and its answer passes validation, otherwise the
     * fixed texts. {@code failure} records why the model's text was not used.
     */
    record Wording(String source, String summary, List<String> texts, LlmResponse response, String failure) {
    }

    Wording word(BuyerProfile buyer, List<RankedRecommendation> ranked) {
        List<String> names = ranked.stream().map(recommendation -> name(recommendation.listing())).toList();
        List<String> templates = new ArrayList<>();
        for (int index = 0; index < ranked.size(); index++) {
            templates.add(RecommendationTemplates.item(ranked.get(index), names.get(index), buyer.language()));
        }
        String templateSummary = RecommendationTemplates.summary(ranked.size(), buyer.language());
        if (ranked.isEmpty()) {
            return new Wording(SOURCE_TEMPLATE, templateSummary, templates, null, "NO_RESULTS");
        }
        if (!llmEnabled || StubLlmAdapter.PROVIDER.equalsIgnoreCase(provider)) {
            return new Wording(SOURCE_TEMPLATE, templateSummary, templates, null, "LLM_NOT_CONFIGURED");
        }
        List<RecommendationExplanationValidator.ItemFacts> facts = new ArrayList<>();
        String content = modelInput(buyer, ranked, facts);
        LlmResponse response;
        try {
            response = llmPort.complete(new LlmRequest(AiUseCase.BUYER_RECOMMENDATION,
                    AiPrompts.RECOMMENDATION_SYSTEM, content, null, maxOutputTokens, true));
        } catch (LlmUnavailableException exception) {
            return new Wording(SOURCE_TEMPLATE, templateSummary, templates, null, exception.getCode());
        } catch (RuntimeException exception) {
            // The explanation is optional: any provider failure falls back to the fixed texts.
            return new Wording(SOURCE_TEMPLATE, templateSummary, templates, null, AiErrorCodes.AI_PROVIDER_ERROR);
        }
        Set<String> extraNumbers = new HashSet<>();
        extraNumbers.add(plain(buyer.budgetMax()));
        if (buyer.budgetMin() != null) {
            extraNumbers.add(plain(buyer.budgetMin()));
        }
        extraNumbers.add(String.valueOf(ranked.size()));
        RecommendationExplanationValidator.Result result = new RecommendationExplanationValidator(objectMapper)
                .validate(response.content(), facts, extraNumbers);
        if (!result.valid()) {
            return new Wording(SOURCE_TEMPLATE, templateSummary, templates, response,
                    AiErrorCodes.AI_OUTPUT_INVALID + ":" + result.failure());
        }
        return new Wording(SOURCE_MODEL, result.explanation().summary(), result.explanation().texts(), response, null);
    }

    /** JSON data for the model (refs L1..Ln instead of ids) and, in {@code facts}, what the validator may accept. */
    String modelInput(BuyerProfile buyer, List<RankedRecommendation> ranked,
                      List<RecommendationExplanationValidator.ItemFacts> facts) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("language", buyer.language());
        ObjectNode criteria = root.putObject("buyer");
        criteria.put("usage", buyer.usage() == null ? null : buyer.usage().name());
        ArrayNode priorities = criteria.putArray("priorities");
        buyer.priorities().stream().map(Enum::name).sorted().forEach(priorities::add);
        criteria.put("budgetMax", plainNumber(buyer.budgetMax()));
        criteria.put("currency", buyer.currency());
        ArrayNode items = root.putArray("items");
        for (RankedRecommendation recommendation : ranked) {
            MarketListing listing = recommendation.listing();
            String ref = "L" + recommendation.rank();
            ObjectNode item = items.addObject();
            item.put("ref", ref);
            item.put("rank", recommendation.rank());
            item.put("title", name(listing));
            item.put("brand", listing.brand());
            item.put("model", listing.model());
            if (listing.modelYear() != null) {
                item.put("year", listing.modelYear());
            }
            if (listing.mileage() != null) {
                item.put("mileageKm", listing.mileage());
            }
            item.put("price", plainNumber(listing.price()));
            item.put("currency", listing.currency());
            ArrayNode pros = item.putArray("pros");
            recommendation.pros().stream().map(RecommendationReason::name).forEach(pros::add);
            ArrayNode cons = item.putArray("cons");
            recommendation.cons().stream().map(RecommendationReason::name).forEach(cons::add);
            Set<String> numbers = new HashSet<>();
            numbers.add(String.valueOf(recommendation.rank()));
            if (listing.modelYear() != null) {
                numbers.add(String.valueOf(listing.modelYear()));
            }
            if (listing.mileage() != null) {
                numbers.add(String.valueOf(listing.mileage()));
            }
            numbers.add(plain(listing.price()));
            numbers.addAll(RecommendationExplanationValidator.words(name(listing)).stream()
                    .filter(word -> word.chars().allMatch(Character::isDigit))
                    .toList());
            facts.add(new RecommendationExplanationValidator.ItemFacts(ref, listing.brand(), listing.model(), numbers));
        }
        return root.toString();
    }

    private String inputRefs(PricingRequests.Recommend request, BuyerProfile buyer, List<MarketListing> candidates,
                             Map<UUID, FairPriceResult> prices) {
        ObjectNode root = objectMapper.createObjectNode();
        ObjectNode criteria = root.putObject("criteria");
        criteria.put("budgetMax", buyer.budgetMax());
        criteria.put("budgetMin", buyer.budgetMin());
        criteria.put("currency", buyer.currency());
        criteria.put("usage", buyer.usage() == null ? null : buyer.usage().name());
        criteria.set("priorities", objectMapper.valueToTree(buyer.priorities().stream().map(Enum::name).sorted()
                .toList()));
        criteria.set("bodyTypes", objectMapper.valueToTree(buyer.bodyTypes()));
        criteria.set("fuels", objectMapper.valueToTree(buyer.fuels()));
        criteria.set("transmissions", objectMapper.valueToTree(buyer.transmissions()));
        criteria.set("features", objectMapper.valueToTree(buyer.features()));
        criteria.put("minYear", request.minYear());
        criteria.put("maxMileage", request.maxMileage());
        criteria.put("language", buyer.language());
        ArrayNode candidateNodes = root.putArray("candidates");
        for (MarketListing candidate : candidates) {
            ObjectNode node = candidateNodes.addObject();
            node.put("id", candidate.id().toString());
            FairPriceResult price = prices.get(candidate.id());
            node.put("fairPriceInferenceId", price == null ? null : price.inferenceId().toString());
        }
        root.set("parameters", objectMapper.valueToTree(settings.recommendation()));
        return root.toString();
    }

    private String output(List<RankedRecommendation> ranked, Wording wording, Map<UUID, FairPriceResult> prices) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("rulesVersion", RecommendationRules.VERSION);
        root.put("explanationSource", wording.source());
        root.put("modelFailure", wording.failure());
        ArrayNode items = root.putArray("items");
        for (RankedRecommendation recommendation : ranked) {
            ObjectNode item = items.addObject();
            item.put("rank", recommendation.rank());
            item.put("listingId", recommendation.listing().id().toString());
            item.put("score", recommendation.score());
            item.put("sponsored", recommendation.sponsored());
            item.set("pros", objectMapper.valueToTree(recommendation.pros().stream().map(Enum::name).toList()));
            item.set("cons", objectMapper.valueToTree(recommendation.cons().stream().map(Enum::name).toList()));
            FairPriceEstimate estimate = recommendation.fairPrice();
            item.put("pricePosition", estimate == null || estimate.position() == null ? null
                    : estimate.position().name());
            FairPriceResult price = prices.get(recommendation.listing().id());
            item.put("fairPriceInferenceId", price == null ? null : price.inferenceId().toString());
        }
        return root.toString();
    }

    /** The explanation exactly as delivered: summary and each text, in order. */
    static String delivered(Wording wording) {
        List<String> parts = new ArrayList<>();
        parts.add(wording.summary());
        parts.addAll(wording.texts());
        return String.join(ITEM_SEPARATOR, parts);
    }

    static BigDecimal meanConfidence(List<RankedRecommendation> ranked) {
        List<BigDecimal> values = ranked.stream()
                .map(RankedRecommendation::fairPrice)
                .filter(estimate -> estimate != null && estimate.status().hasRange())
                .map(FairPriceEstimate::confidence)
                .toList();
        if (values.isEmpty()) {
            return null;
        }
        BigDecimal sum = values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(values.size()), 2, RoundingMode.HALF_UP);
    }

    static String name(MarketListing listing) {
        List<String> parts = new ArrayList<>();
        if (listing.brand() != null) {
            parts.add(listing.brand());
        }
        if (listing.model() != null) {
            parts.add(listing.model());
        }
        if (listing.modelYear() != null) {
            parts.add(String.valueOf(listing.modelYear()));
        }
        if (parts.isEmpty() && listing.title() != null) {
            parts.add(listing.title());
        }
        return String.join(" ", parts);
    }

    static BigDecimal plainNumber(BigDecimal value) {
        return value == null ? null : value.setScale(0, RoundingMode.HALF_UP);
    }

    static String plain(BigDecimal value) {
        return value == null ? "" : value.setScale(0, RoundingMode.HALF_UP).toPlainString();
    }
}
