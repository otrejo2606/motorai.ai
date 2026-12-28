package ai.motoria.ai.service;

import ai.motoria.ai.domain.AiInference;
import ai.motoria.ai.domain.AiUseCase;
import ai.motoria.ai.domain.ConfidenceLevel;
import ai.motoria.ai.domain.PriceEstimateStatus;
import ai.motoria.ai.domain.ReferencePrice;
import ai.motoria.ai.exception.AiErrorCodes;
import ai.motoria.ai.integration.ExternalPriceSourcePort;
import ai.motoria.ai.repository.ReferencePriceRepository;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.DamageSummary;
import ai.motoria.common.port.InspectionDamagePort;
import ai.motoria.common.port.CurrencyConversionPort;
import ai.motoria.common.port.ListingFairPricePort;
import ai.motoria.common.port.ListingMarketPort;
import ai.motoria.common.port.MarketListing;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.quarkus.cache.CacheResult;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Use case PRICE_ESTIMATE (add-comparador-precio, design D4 and D9): own comparables through {@link ListingMarketPort},
 * damages through {@link InspectionDamagePort}, ADMIN reference prices and the (empty) external source, then
 * {@link FairPriceModel}. Every computed estimate is recorded in ai_inference before it is delivered; the result is kept
 * in the {@code fair-price} cache (Caffeine, a few minutes), so repeated views show the same recorded estimate and do
 * not flood the table. Loading or retiring a reference price empties the cache. Every computation also stores the
 * verdict of the card of the search through {@link ListingFairPricePort} (add-disponibilidad-publica-precio-tarjeta).
 */
@ApplicationScoped
public class FairPriceService {

    static final String PROVIDER = "motoria";
    static final ZoneId ZONE = ZoneId.of("America/Costa_Rica");

    @Inject
    ListingMarketPort listingMarketPort;

    @Inject
    InspectionDamagePort inspectionDamagePort;

    @Inject
    CurrencyConversionPort currencyConversionPort;

    @Inject
    ReferencePriceRepository referencePriceRepository;

    @Inject
    ExternalPriceSourcePort externalPriceSource;

    @Inject
    PricingSettings settings;

    @Inject
    AiInferenceRecorder recorder;

    @Inject
    ObjectMapper objectMapper;

    @Inject
    ListingFairPricePort listingFairPricePort;

    /**
     * Fair price of a PUBLISHED listing.
     *
     * @throws NotFoundException PRICING_LISTING_NOT_FOUND when the listing does not exist or is not published
     */
    @CacheResult(cacheName = "fair-price")
    @Transactional
    public FairPriceResult estimate(UUID listingId) {
        MarketListing subject = listingMarketPort.findListing(listingId)
                .filter(MarketListing::isPublished)
                .orElseThrow(() -> new NotFoundException(AiErrorCodes.PRICING_LISTING_NOT_FOUND,
                        "The listing does not exist or is not published"));
        return compute(subject);
    }

    /**
     * Recomputes the fair price of a PUBLISHED listing outside the cache, for the verdict of the card
     * (add-disponibilidad-publica-precio-tarjeta, {@link FairPriceVerdictJob}). Like every computation it is recorded in
     * ai_inference and stores the verdict.
     *
     * @return false when the listing does not exist, is not published any more or has no public price or currency
     *         («Precio a consultar»): nothing is computed nor recorded
     */
    @Transactional
    public boolean refresh(UUID listingId) {
        Optional<MarketListing> subject = listingMarketPort.findListing(listingId)
                .filter(MarketListing::isPublished)
                .filter(listing -> listing.price() != null && listing.currency() != null);
        if (subject.isEmpty()) {
            return false;
        }
        compute(subject.get());
        return true;
    }

    FairPriceResult compute(MarketListing subject) {
        long start = System.nanoTime();
        PricingParameters parameters = settings.pricing();
        FairPriceModel model = new FairPriceModel(parameters);
        ComparableRules rules = new ComparableRules(parameters);

        // Audit finding 5: the comparables come in any currency and are compared in the currency of the listing.
        List<MarketListing> comparables = subject.brand() == null || subject.model() == null
                ? List.of()
                : ComparableCurrency.convert(listingMarketPort.search(rules.pricingQuery(subject)), subject.currency(),
                        currencyConversionPort == null ? null : currencyConversionPort.colonesPerDollar());
        Set<UUID> inspections = new HashSet<>();
        if (subject.inspectionId() != null) {
            inspections.add(subject.inspectionId());
        }
        comparables.stream().map(MarketListing::inspectionId).filter(id -> id != null).forEach(inspections::add);
        Map<UUID, DamageSummary> damages = inspections.isEmpty() ? Map.of()
                : inspectionDamagePort.summarize(inspections);
        List<PricedComparable> priced = comparables.stream()
                .map(comparable -> new PricedComparable(comparable,
                        comparable.inspectionId() == null ? null : damages.get(comparable.inspectionId())))
                .toList();
        DamageSummary subjectDamage = subject.inspectionId() == null ? null
                : damages.getOrDefault(subject.inspectionId(), DamageSummary.NONE);
        List<ReferencePoint> references = references(subject, parameters);

        FairPriceEstimate estimate = model.estimate(subject, subjectDamage, priced, references);
        Instant computedAt = Instant.now();
        AiInference inference = AiInference.start(AiUseCase.PRICE_ESTIMATE, PROVIDER, FairPriceModel.VERSION,
                parametersVersion(parameters), subject.id(), inputRefs(subject, priced, references, parameters), null);
        inference.succeed(objectMapper.valueToTree(estimate).toString(), estimate.confidence(), explanation(estimate),
                (System.nanoTime() - start) / 1_000_000L, null, null, null);
        recorder.save(inference);
        recordVerdict(subject, estimate, computedAt);
        return new FairPriceResult(subject.id(), inference.getId(), estimate, parameters.minComparables(), computedAt);
    }

    /**
     * Stores the verdict of the card through {@link ListingFairPricePort} (add-disponibilidad-publica-precio-tarjeta).
     * A failure is only logged: the fair price is delivered anyway and the job tries again on its next run.
     */
    void recordVerdict(MarketListing subject, FairPriceEstimate estimate, Instant checkedAt) {
        if (listingFairPricePort == null) {
            return;
        }
        try {
            listingFairPricePort.saveVerdict(new ListingFairPricePort.Verdict(subject.id(), verdictPosition(estimate),
                    checkedAt, subject.price(), subject.currency()));
        } catch (RuntimeException exception) {
            Log.warnv("Fair price verdict not stored | listing={0} error={1}", subject.id(),
                    exception.getClass().getSimpleName());
        }
    }

    /**
     * Position shown on the card: only for a valid estimate (ESTIMATED or REFERENCE_BASED) whose confidence is not low;
     * null otherwise, so the card never claims a fair price the detail would show as uncertain.
     */
    static String verdictPosition(FairPriceEstimate estimate) {
        if (estimate == null || estimate.position() == null || estimate.confidenceLevel() == null
                || estimate.confidenceLevel() == ConfidenceLevel.LOW) {
            return null;
        }
        boolean valid = estimate.status() == PriceEstimateStatus.ESTIMATED
                || estimate.status() == PriceEstimateStatus.REFERENCE_BASED;
        return valid ? estimate.position().name() : null;
    }

    List<ReferencePoint> references(MarketListing subject, PricingParameters parameters) {
        if (subject.brand() == null || subject.model() == null || subject.modelYear() == null
                || subject.currency() == null) {
            return List.of();
        }
        int yearFrom = subject.modelYear() - parameters.yearWindow();
        int yearTo = subject.modelYear() + parameters.yearWindow();
        List<ReferencePoint> points = new ArrayList<>();
        // add-catalogo-vehiculos (design D7): the catalog model of the listing, with the text as fallback; when some
        // reference has the version of the listing, only those count.
        sameVersion(referencePriceRepository.listInForce(subject.countryCode(), subject.brand(), subject.model(),
                        subject.catalogModelCode(), subject.currency(), yearFrom, yearTo, LocalDate.now(ZONE)),
                subject.catalogVersionCode())
                .forEach(reference -> points.add(new ReferencePoint(reference.getId().toString(), reference.getPrice(),
                        reference.getModelYear(), reference.getMileageMin(), reference.getMileageMax(),
                        reference.getSourceName())));
        points.addAll(externalPriceSource.lookup(subject.countryCode(), subject.brand(), subject.model(), yearFrom,
                yearTo, subject.currency()));
        return points;
    }

    /** The references of that catalog version when there is any; otherwise all of them. */
    static List<ReferencePrice> sameVersion(List<ReferencePrice> references, String versionCode) {
        if (versionCode == null) {
            return references;
        }
        List<ReferencePrice> exact = references.stream()
                .filter(reference -> versionCode.equals(reference.getCatalogVersionCode()))
                .toList();
        return exact.isEmpty() ? references : exact;
    }

    private String inputRefs(MarketListing subject, List<PricedComparable> comparables,
                             List<ReferencePoint> references, PricingParameters parameters) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("listingId", subject.id().toString());
        root.put("price", subject.price());
        root.put("currency", subject.currency());
        ArrayNode comparableNodes = root.putArray("comparables");
        for (PricedComparable comparable : comparables) {
            ObjectNode node = comparableNodes.addObject();
            node.put("id", comparable.listing().id().toString());
            node.put("status", comparable.listing().status());
            node.put("price", comparable.listing().price());
            node.put("inspected", comparable.damage() != null);
        }
        ArrayNode referenceNodes = root.putArray("references");
        for (ReferencePoint reference : references) {
            ObjectNode node = referenceNodes.addObject();
            node.put("ref", reference.ref());
            node.put("source", reference.source());
        }
        root.put("externalSource", externalPriceSource.sourceName());
        root.set("parameters", objectMapper.valueToTree(parameters));
        return root.toString();
    }

    /** Short ASCII trace of what was delivered (the full estimate is in output_json). */
    static String explanation(FairPriceEstimate estimate) {
        StringBuilder text = new StringBuilder("status=").append(estimate.status().name());
        if (estimate.position() != null) {
            text.append("; position=").append(estimate.position().name());
        }
        text.append("; confidence=").append(estimate.confidenceLevel().name());
        text.append("; own=").append(estimate.ownComparables());
        text.append("; sold=").append(estimate.soldComparables());
        text.append("; references=").append(estimate.referenceCount());
        text.append("; factors=");
        List<String> codes = estimate.factors().stream()
                .filter(factor -> factor.code().movesPrice())
                .map(factor -> factor.code().name())
                .toList();
        text.append(String.join(",", codes));
        return text.toString();
    }

    /** Version of the coefficients in force, so a change of configuration is visible in ai_inference. */
    static String parametersVersion(PricingParameters parameters) {
        return "params-" + Integer.toHexString(parameters.hashCode());
    }
}
