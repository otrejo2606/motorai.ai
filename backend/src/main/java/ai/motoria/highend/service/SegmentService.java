package ai.motoria.highend.service;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ExchangeRatePort;
import ai.motoria.common.port.ListingSegmentPort;
import ai.motoria.highend.domain.CollectionProfile;
import ai.motoria.highend.domain.CollectionStatus;
import ai.motoria.highend.domain.ListingSegment;
import ai.motoria.highend.domain.SegmentRuleSet;
import ai.motoria.highend.domain.SegmentSettings;
import ai.motoria.highend.dto.HighEndRequests;
import ai.motoria.highend.dto.HighEndViews;
import ai.motoria.highend.exception.HighEndErrorCodes;
import ai.motoria.highend.repository.CollectionProfileRepository;
import ai.motoria.highend.repository.ListingSegmentRepository;
import ai.motoria.highend.repository.SegmentSettingsRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Segments of «Gama alta y colección» (add-gama-alta-coleccion): evaluates the rules of a listing, keeps why it is
 * high-end, applies the manual decisions of the backoffice and the seller's options, and copies the public flags to
 * the listing module.
 */
@ApplicationScoped
public class SegmentService {

    static final ZoneId COSTA_RICA = ZoneId.of("America/Costa_Rica");

    @Inject
    SegmentSettingsRepository settingsRepository;

    @Inject
    ListingSegmentRepository segments;

    @Inject
    CollectionProfileRepository profiles;

    @Inject
    ListingSegmentPort listings;

    /** The exchange rate the system already uses for dollars (financing and assisted sale): the fallback. */
    @ConfigProperty(name = "motoria.financing.usd-crc-rate", defaultValue = "505.00")
    BigDecimal usdCrcRate;

    /** add-tipo-cambio-bccr: the daily BCCR reference rate in force, when one is loaded. */
    @Inject
    ExchangeRatePort dailyRate;

    // ---------- Rules ----------

    @Transactional
    public HighEndViews.Rules rules() {
        return toView(settingsRepository.current());
    }

    /** Saves the rules (ADMIN) and evaluates every active listing again. */
    @Transactional
    public HighEndViews.Rules updateRules(HighEndRequests.Rules request, String subject) {
        for (String rule : request.modelRules()) {
            int separator = rule.indexOf(':');
            if (separator <= 0 || separator == rule.strip().length() - 1) {
                throw new InvalidRequestException(HighEndErrorCodes.HIGH_END_INVALID,
                        "A model rule is MAKE:MODEL, for example TOYOTA:LAND-CRUISER", List.of(rule));
            }
        }
        SegmentSettings settings = settingsRepository.findByIdOptional(SegmentSettings.SINGLETON).orElseGet(() -> {
            SegmentSettings created = SegmentSettings.defaults();
            settingsRepository.persist(created);
            return created;
        });
        settings.change(new SegmentSettings.Change(request.premiumMakes(), request.modelRules(),
                request.versionKeywords(), request.priceRuleEnabled(), request.priceThresholdCrc(),
                request.collectionMinAgeYears(), request.depositAmountCrc(), request.depositAmountUsd(),
                request.reservationDays(),
                request.inspectionValidDays(), request.legalNote()), subject, Instant.now());
        Log.infov("high_end.rules.updated by={0}", subject);
        return toView(settings);
    }

    public SegmentSettings settings() {
        return settingsRepository.current();
    }

    public BigDecimal usdCrcRate() {
        return dailyRate == null ? usdCrcRate : dailyRate.colonesPerDollarOr(usdCrcRate);
    }

    // ---------- Evaluation ----------

    /** Evaluates one listing with the current rules and stores the result (also on the listing). */
    @Transactional
    public Optional<ListingSegment> evaluate(UUID listingId) {
        Optional<ListingSegmentPort.Facts> facts = listings.facts(listingId);
        if (facts.isEmpty()) {
            return Optional.empty();
        }
        SegmentRuleSet rules = settingsRepository.current().ruleSet(usdCrcRate());
        return Optional.of(evaluate(facts.get(), rules));
    }

    ListingSegment evaluate(ListingSegmentPort.Facts facts, SegmentRuleSet rules) {
        ListingSegment segment = segments.findByIdOptional(facts.listingId()).orElse(null);
        SegmentRuleSet.Evaluation evaluation = rules.evaluate(facts);
        if (segment == null) {
            if (evaluation.reasons().isEmpty()) {
                // Nothing to keep: the listing is not high-end and the seller did not touch the options.
                listings.applySegment(facts.listingId(), false, false, false);
                return ListingSegment.create(facts.listingId(), facts.sellerId());
            }
            segment = ListingSegment.create(facts.listingId(), facts.sellerId());
            segments.persist(segment);
        }
        segment.applyDecision(SegmentRuleSet.decide(evaluation, segment.getOverride()), Instant.now());
        if (segment.checkModelYear(facts.modelYear())) {
            Log.infov("high_end.collection.back_to_review listing={0} reason=model_year", facts.listingId());
        }
        publish(segment);
        return segment;
    }

    /** Evaluates every active listing (after a change of the rules, and by the job for price edits). */
    public int evaluateAll() {
        int evaluated = 0;
        UUID after = null;
        while (true) {
            List<UUID> ids = listings.activeListingIds(after, 200);
            if (ids.isEmpty()) {
                return evaluated;
            }
            for (UUID id : ids) {
                try {
                    if (evaluate(id).isPresent()) {
                        evaluated++;
                    }
                } catch (RuntimeException exception) {
                    Log.warnv("high_end.evaluate_failed listing={0} error={1}", id, exception.getClass().getSimpleName());
                }
            }
            after = ids.get(ids.size() - 1);
        }
    }

    /** Copies the public flags to the listing module. */
    void publish(ListingSegment segment) {
        listings.applySegment(segment.getListingId(), segment.isHighEnd(), segment.isCollection(),
                segment.isPriceOnRequest());
    }

    // ---------- Seller ----------

    @Transactional
    public ListingSegment ownSegment(UUID sellerId, UUID listingId) {
        ListingSegmentPort.Facts facts = ownFacts(sellerId, listingId);
        return segmentFor(facts);
    }

    @Transactional
    public ListingSegment changeOptions(UUID sellerId, UUID listingId, HighEndRequests.Options options) {
        ListingSegmentPort.Facts facts = ownFacts(sellerId, listingId);
        ListingSegment segment = segmentFor(facts);
        segment.changeOptions(options.priceOnRequest(), options.verifiedBuyersOnly());
        publish(segment);
        return segment;
    }

    /** Marks or unmarks a collection vehicle and keeps its data; the backoffice must approve the mark. */
    @Transactional
    public ListingSegment markCollection(UUID sellerId, UUID listingId, HighEndRequests.CollectionMark request) {
        ListingSegmentPort.Facts facts = ownFacts(sellerId, listingId);
        ListingSegment segment = segmentFor(facts);
        if (!request.collection()) {
            segment.unmarkCollection();
            publish(segment);
            return segment;
        }
        int minAge = settingsRepository.current().getCollectionMinAgeYears();
        if (!collectionEligible(facts.modelYear(), minAge)) {
            throw new BusinessRuleException(HighEndErrorCodes.HIGH_END_COLLECTION_TOO_RECENT,
                    "A collection vehicle has at least " + minAge + " years", List.of(String.valueOf(minAge)));
        }
        CollectionProfile profile = profiles.findByIdOptional(listingId).orElseGet(() -> {
            CollectionProfile created = CollectionProfile.create(listingId);
            profiles.persist(created);
            return created;
        });
        boolean changed = profile.declare(new CollectionProfile.Declaration(request.engineDescription(), request.engineOriginal(),
                request.numbersMatching(), request.gearboxDescription(), request.gearboxOriginal(),
                request.factoryPaint(), request.paintColor(), request.restorationLevel(), request.restorationYear(),
                request.conditionSummary(), request.ownersCount(), request.ownerStory()));
        segment.markCollection(changed, facts.modelYear());
        publish(segment);
        return segment;
    }

    public static boolean collectionEligible(Integer modelYear, int minAgeYears) {
        return modelYear != null && LocalDate.now(COSTA_RICA).getYear() - modelYear >= minAgeYears;
    }

    // ---------- Backoffice ----------

    @Transactional
    public PageResponse<HighEndViews.BackofficeSegment> search(Boolean highEnd, CollectionStatus collectionStatus,
                                                               boolean overridden, int page, int size) {
        PanacheQuery<ListingSegment> query = segments.search(highEnd, collectionStatus, overridden, page, size);
        List<HighEndViews.BackofficeSegment> items = query.list().stream().map(this::toBackoffice).toList();
        return new PageResponse<>(items, page, size, query.count());
    }

    @Transactional
    public ListingSegment override(UUID listingId, HighEndRequests.ManualDecision request, String subject) {
        ListingSegmentPort.Facts facts = listings.facts(listingId).orElseThrow(SegmentService::listingNotFound);
        if (request.override() != null && (request.reason() == null || request.reason().isBlank())) {
            throw new InvalidRequestException(HighEndErrorCodes.HIGH_END_INVALID, "A manual decision needs a reason");
        }
        ListingSegment segment = segmentFor(facts);
        segment.override(request.override(), request.reason(), subject, Instant.now());
        segment.applyDecision(SegmentRuleSet.decide(settingsRepository.current().ruleSet(usdCrcRate()).evaluate(facts),
                segment.getOverride()), Instant.now());
        publish(segment);
        Log.infov("high_end.override listing={0} override={1} by={2}", listingId, request.override(), subject);
        return segment;
    }

    @Transactional
    public ListingSegment reviewCollection(UUID listingId, HighEndRequests.CollectionReview request, String subject) {
        ListingSegment segment = segments.findForUpdate(listingId).orElseThrow(SegmentService::listingNotFound);
        if (segment.getCollectionStatus() == CollectionStatus.NONE) {
            throw new BusinessRuleException(HighEndErrorCodes.HIGH_END_NOT_COLLECTION,
                    "The seller did not mark it as a collection vehicle");
        }
        if (!request.approve() && (request.note() == null || request.note().isBlank())) {
            throw new InvalidRequestException(HighEndErrorCodes.HIGH_END_INVALID, "A rejection needs a reason");
        }
        segment.reviewCollection(request.approve(), request.note(), subject, Instant.now());
        publish(segment);
        Log.infov("high_end.collection.reviewed listing={0} approved={1} by={2}", listingId, request.approve(), subject);
        return segment;
    }

    public HighEndViews.BackofficeSegment toBackoffice(ListingSegment segment) {
        Optional<ListingSegmentPort.Facts> facts = listings.facts(segment.getListingId());
        return new HighEndViews.BackofficeSegment(segment.getListingId(),
                facts.map(ListingSegmentPort.Facts::displayName).orElse(null),
                facts.map(ListingSegmentPort.Facts::publicCode).orElse(null),
                facts.map(ListingSegmentPort.Facts::status).orElse(null),
                facts.map(ListingSegmentPort.Facts::price).orElse(null),
                facts.map(ListingSegmentPort.Facts::currency).orElse(null),
                facts.map(ListingSegmentPort.Facts::modelYear).orElse(null),
                segment.isHighEnd(), segment.getReasons(), segment.getMatchedRule(), segment.getOverride(),
                segment.getOverrideReason(), segment.getOverrideBy(), segment.getOverrideAt(),
                segment.getCollectionStatus(), segment.getCollectionNote(), segment.isPriceOnRequest(),
                segment.isVerifiedBuyersOnly(), segment.getEvaluatedAt());
    }

    // ---------- Helpers ----------

    /** The stored segment of a listing, created (and evaluated) on first use. */
    ListingSegment segmentFor(ListingSegmentPort.Facts facts) {
        Optional<ListingSegment> stored = segments.findForUpdate(facts.listingId());
        if (stored.isPresent()) {
            return stored.get();
        }
        ListingSegment segment = ListingSegment.create(facts.listingId(), facts.sellerId());
        segment.applyDecision(SegmentRuleSet.decide(settingsRepository.current().ruleSet(usdCrcRate()).evaluate(facts),
                null), Instant.now());
        segments.persist(segment);
        return segment;
    }

    ListingSegmentPort.Facts ownFacts(UUID sellerId, UUID listingId) {
        ListingSegmentPort.Facts facts = listings.facts(listingId).orElseThrow(SegmentService::listingNotFound);
        if (!facts.sellerId().equals(sellerId)) {
            throw new ForbiddenOperationException(HighEndErrorCodes.HIGH_END_LISTING_NOT_FOUND,
                    "The listing is not yours");
        }
        return facts;
    }

    static NotFoundException listingNotFound() {
        return new NotFoundException(HighEndErrorCodes.HIGH_END_LISTING_NOT_FOUND, "Listing not found");
    }

    HighEndViews.Rules toView(SegmentSettings settings) {
        return new HighEndViews.Rules(settings.getPremiumMakes(), settings.getModelRules(),
                settings.getVersionKeywords(), settings.isPriceRuleEnabled(), settings.getPriceThresholdCrc(),
                usdCrcRate(), settings.getCollectionMinAgeYears(), settings.getDepositAmountCrc(),
                settings.getDepositAmountUsd(), settings.getReservationDays(), settings.getInspectionValidDays(), settings.getLegalNote(),
                settings.getUpdatedAt(), settings.getUpdatedBy());
    }
}
