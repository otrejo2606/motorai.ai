package ai.motoria.inspection.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.AuditSubject;
import ai.motoria.common.port.ListingInspectionPort;
import ai.motoria.common.port.ListingInspectionSnapshot;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaReadUrl;
import ai.motoria.common.port.TiveReaderPort;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.security.Roles;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.TiveCard;
import ai.motoria.inspection.domain.TiveCardParser;
import ai.motoria.inspection.domain.TiveCardStatus;
import ai.motoria.inspection.domain.TiveData;
import ai.motoria.inspection.domain.TivePolicy;
import ai.motoria.inspection.domain.TiveRating;
import ai.motoria.inspection.dto.TiveViews;
import ai.motoria.inspection.exception.InspectionErrorCodes;
import ai.motoria.inspection.integration.TiveFileExtractor;
import ai.motoria.inspection.repository.InspectionRepository;
import ai.motoria.inspection.repository.TiveCardRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * TIVE card of DEKRA (add-lectura-tive-dekra). Only the seller uploads it (when publishing and later from «Mis
 * anuncios"); Motoria reads it (rules for the text of a PDF, the AI reading for a photo or a scanned PDF), validates it
 * against the listing and keeps the original file as private evidence. An analyst of the backoffice sees the image and
 * the data side by side, corrects and confirms: only a confirmed card counts for the listing's RTV, the traffic light
 * and the seal. The workshop only sees it during the inspection.
 */
@ApplicationScoped
public class TiveCardService {

    static final String EVIDENCE_PREFIX = "generated/listing-tive/";
    static final String SOURCE_RULES = "RULES";
    static final String SOURCE_AI = "AI";
    /** Values the seller sent that are not the server's AI reading of the preview (shown to the analyst). */
    static final String SOURCE_MANUAL = "MANUAL";
    private static final java.security.SecureRandom RANDOM = new java.security.SecureRandom();
    private static final ZoneId ZONE = ZoneId.of("America/Costa_Rica");

    @Inject
    TiveCardRepository repository;

    @Inject
    ListingInspectionPort listingPort;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    InspectionRepository inspectionRepository;

    @Inject
    InspectionAccess inspectionAccess;

    @Inject
    MediaPort mediaPort;

    @Inject
    TiveReaderPort readerPort;

    @Inject
    TiveSettings settings;

    @Inject
    CurrentUser currentUser;

    @Inject
    ObjectMapper objectMapper;

    /** Key of the seal of a preview read by the AI (base64); a random one per process when not configured. */
    @org.eclipse.microprofile.config.inject.ConfigProperty(name = "motoria.inspection.tive.preview-key")
    java.util.Optional<String> previewKey = java.util.Optional.empty();

    private byte[] previewSecret;

    /** What was read from the file, how, and the AI inference behind it. */
    record Reading(TiveData data, String source, boolean aiUsed, String aiError, UUID inferenceId) {
    }

    // ---------- Seller ----------

    /** What the card says and how it compares with the listing; nothing is saved. */
    @Transactional
    public TiveViews.Preview preview(UUID listingId, TiveViews.CardInput input) {
        ListingInspectionSnapshot listing = ownListing(listingId);
        TiveFileExtractor.Extracted extracted = extract(input);
        Reading reading = read(listingId, extracted, null);
        TiveViews.Expected expected = expected(listing);
        LocalDate today = today();
        List<TivePolicy.Check> checks = TivePolicy.validate(reading.data(), policyExpected(expected), settings.policy(), today);
        String token = SOURCE_AI.equals(reading.source()) && reading.inferenceId() != null && reading.aiError() == null
                ? previewToken(listingId, extracted.content(), reading.inferenceId(), reading.data()) : null;
        return new TiveViews.Preview(fileName(input), extracted.contentType(), extracted.content().length,
                reading.source(), reading.aiUsed(), reading.aiError(), reading.data(), TiveViews.CheckView.of(checks),
                TivePolicy.worst(checks), TiveViews.AssessmentView.of(TivePolicy.assess(reading.data(), settings.policy(), today)),
                token == null ? null : reading.inferenceId(), token);
    }

    /**
     * Seal of what the server's AI read in a preview: listing, file, inference and the values (normalized). A submit
     * counts as read by the AI only with the same seal.
     */
    String previewToken(UUID listingId, byte[] content, UUID inferenceId, TiveData data) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(previewSecret(), "HmacSHA256"));
            String payload = listingId + "|" + sha256(content) + "|" + inferenceId + "|"
                    + json(TiveCardParser.clean(data));
            return java.util.HexFormat.of().formatHex(mac.doFinal(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private synchronized byte[] previewSecret() {
        if (previewSecret == null) {
            previewSecret = previewKey.filter(value -> !value.isBlank())
                    .map(value -> java.util.Base64.getDecoder().decode(value.trim()))
                    .orElseGet(() -> {
                        byte[] random = new byte[32];
                        RANDOM.nextBytes(random);
                        return random;
                    });
        }
        return previewSecret;
    }

    /**
     * Sends the card to the analyst: the file is kept as evidence and an earlier card still pending is replaced. The
     * confirmed card, if any, keeps counting until the analyst confirms the new one.
     */
    @Audited
    @Transactional
    public TiveViews.Card submit(UUID listingId, TiveViews.SubmitRequest request) {
        ListingInspectionSnapshot listing = ownListing(listingId);
        TiveFileExtractor.Extracted extracted = extract(request.card());
        Reading reading = read(listingId, extracted, request.proposed(), request.inferenceId(),
                request.previewToken());
        repository.listPendingOf(listingId).forEach(TiveCard::supersede);
        // Before the insert: at most one pending card per listing (partial unique index).
        repository.flush();
        UUID id = UUID.randomUUID();
        String key = EVIDENCE_PREFIX + listingId + "/" + id + "." + extracted.extension();
        // Text cards are stored re-encoded as UTF-8 with an explicit charset, so the analyst's preview shows accents
        // correctly whether the seller's file was UTF-8 or Windows-1252.
        boolean text = extracted.contentType().startsWith("text/") && extracted.text() != null;
        mediaPort.storeGeneratedFile(key,
                text ? extracted.text().getBytes(java.nio.charset.StandardCharsets.UTF_8) : extracted.content(),
                text ? extracted.contentType() + "; charset=utf-8" : extracted.contentType());
        TiveCard card = TiveCard.upload(id, listingId, listing.vehicleId(), listing.sellerId(), key,
                fileName(request.card()), extracted.contentType(), extracted.content().length,
                sha256(extracted.content()), reading.source(), reading.inferenceId(), json(reading.data()));
        repository.persist(card);
        repository.flush();
        Log.infov("inspection.tive.submitted listing={0} card={1} source={2}", listingId, id, reading.source());
        return view(card, expected(listing), true);
    }

    /**
     * The TIVE of a listing. The public sees only the confirmed card, without plate, VIN or card number; the seller
     * and the backoffice also see the pending card and the latest one (a rejection).
     */
    @Transactional
    public TiveViews.ListingTive forListing(UUID listingId) {
        ListingInspectionSnapshot listing = listingPort.findForInspection(listingId)
                .orElseThrow(() -> new NotFoundException(InspectionErrorCodes.TIVE_LISTING_NOT_FOUND, "Listing not found"));
        boolean privileged = currentUser.optionalId().map(id -> id.equals(listing.sellerId())).orElse(false)
                || currentUser.isBackoffice() || currentUser.hasRole(Roles.ADMIN);
        if (!privileged && !"PUBLISHED".equals(listing.status()) && !"SOLD".equals(listing.status())) {
            return TiveViews.ListingTive.NONE;
        }
        return listingTive(listing, privileged, privileged);
    }

    /** The workshop sees the card of the vehicle as a reference during the inspection; it never uploads one. */
    @Transactional
    public TiveViews.ListingTive forInspection(UUID inspectionId) {
        Inspection inspection = inspectionAccess.find(inspectionId);
        if (!inspectionAccess.isSeller(inspection) && !inspectionAccess.isBackoffice()) {
            inspectionAccess.assertOperator(inspection);
        }
        return listingPort.findForInspection(inspection.getListingId())
                .map(listing -> listingTive(listing, true, false))
                .orElse(TiveViews.ListingTive.NONE);
    }

    private TiveViews.ListingTive listingTive(ListingInspectionSnapshot listing, boolean full, boolean withLatest) {
        TiveViews.Expected expected = full ? expected(listing) : null;
        TiveViews.Card verified = repository.findConfirmed(listing.listingId())
                .map(card -> full ? view(card, expected, true) : publicView(card)).orElse(null);
        if (!full) {
            return new TiveViews.ListingTive(verified, null, null);
        }
        TiveViews.Card pending = repository.findPending(listing.listingId())
                .map(card -> view(card, expected, true)).orElse(null);
        TiveViews.Card latest = withLatest ? repository.findLatest(listing.listingId())
                .map(card -> view(card, expected, true)).orElse(null) : null;
        return new TiveViews.ListingTive(verified, pending, latest);
    }

    // ---------- Backoffice ----------

    @Transactional
    public PageResponse<TiveViews.QueueItem> queue(TiveCardStatus status, int page, int size) {
        TiveCardStatus wanted = status == null ? TiveCardStatus.PENDING_REVIEW : status;
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        LocalDate today = today();
        List<TiveViews.QueueItem> items = repository.page(wanted, safePage, safeSize).stream().map(card -> {
            TiveData data = data(card);
            TiveViews.Expected expected = listingPort.findForInspection(card.getListingId()).map(this::expected).orElse(null);
            List<TivePolicy.Check> checks = TivePolicy.validate(data, policyExpected(expected), settings.policy(), today);
            return new TiveViews.QueueItem(card.getId(), card.getListingId(), card.getStatus(), card.getSource(),
                    card.getCreatedAt(), data.plate(), data.brand(), data.style(), data.modelYear(),
                    TivePolicy.assess(data, settings.policy(), today).outcome(), TivePolicy.worst(checks));
        }).toList();
        return new PageResponse<>(items, safePage, safeSize, repository.countByStatus(wanted));
    }

    @Transactional
    public TiveViews.Review review(UUID cardId) {
        TiveCard card = find(cardId);
        TiveViews.Expected expected = listingPort.findForInspection(card.getListingId()).map(this::expected).orElse(null);
        boolean otherConfirmed = repository.findConfirmed(card.getListingId())
                .map(other -> !other.getId().equals(card.getId())).orElse(false);
        return new TiveViews.Review(view(card, expected, true), readJson(card.getExtracted()), expected, otherConfirmed);
    }

    /** Checks and classification of the data as the analyst is correcting it; nothing is saved. */
    @Transactional
    public TiveViews.Preview check(UUID cardId, TiveData data) {
        TiveCard card = find(cardId);
        TiveData clean = TiveCardParser.clean(data);
        TiveViews.Expected expected = listingPort.findForInspection(card.getListingId()).map(this::expected).orElse(null);
        LocalDate today = today();
        List<TivePolicy.Check> checks = TivePolicy.validate(clean, policyExpected(expected), settings.policy(), today);
        return new TiveViews.Preview(card.getFileName(), card.getContentType(), card.getSizeBytes(), card.getSource(),
                SOURCE_AI.equals(card.getSource()), null, clean, TiveViews.CheckView.of(checks), TivePolicy.worst(checks),
                TiveViews.AssessmentView.of(TivePolicy.assess(clean, settings.policy(), today)));
    }

    /**
     * The analyst confirms the data (corrected or not). The card replaces the earlier confirmed one, the listing's RTV
     * becomes «verified with the TIVE card» and the seal is evaluated again (a MUY GRAVE defect suspends it).
     */
    @Audited
    @Transactional
    public TiveViews.Review confirm(UUID cardId, TiveViews.ConfirmRequest request) {
        TiveCard card = find(cardId);
        assertNotSeller(card);
        if (card.getStatus() != TiveCardStatus.PENDING_REVIEW && card.getStatus() != TiveCardStatus.CONFIRMED) {
            throw new InvalidStateException(InspectionErrorCodes.TIVE_CARD_INVALID_STATE,
                    "The TIVE card was rejected or replaced");
        }
        TiveData data = TiveCardParser.clean(request.data());
        LocalDate today = today();
        TivePolicy.Assessment assessment = TivePolicy.assess(data, settings.policy(), today);
        repository.findConfirmed(card.getListingId()).filter(other -> !other.getId().equals(card.getId()))
                .ifPresent(TiveCard::supersede);
        // Before the update: at most one confirmed card per listing (partial unique index).
        repository.flush();
        card.confirm(json(data), data, assessment, AuditSubject.current(), request.note(), Instant.now());
        repository.flush();
        listingPort.recordVerifiedRtv(card.getListingId(), assessment.rtvCurrent());
        Log.infov("inspection.tive.confirmed card={0} listing={1} outcome={2}", card.getId(), card.getListingId(),
                assessment.outcome());
        return review(cardId);
    }

    @Audited
    @Transactional
    public TiveViews.Review reject(UUID cardId, String note) {
        TiveCard card = find(cardId);
        assertNotSeller(card);
        if (note == null || note.isBlank()) {
            throw new BusinessRuleException(InspectionErrorCodes.TIVE_NOTE_REQUIRED, "Explain why the card is rejected");
        }
        if (card.getStatus() != TiveCardStatus.PENDING_REVIEW) {
            throw new InvalidStateException(InspectionErrorCodes.TIVE_CARD_INVALID_STATE, "Only a pending card is rejected");
        }
        card.reject(AuditSubject.current(), note, Instant.now());
        return review(cardId);
    }

    /** Short-lived link to the original file (private evidence). */
    @Transactional
    public TiveViews.FileView file(UUID cardId) {
        TiveCard card = find(cardId);
        MediaReadUrl url = mediaPort.generatedFileReadUrl(card.getStorageKey());
        return new TiveViews.FileView(url.url(), url.expiresAt(), card.getFileName(), card.getContentType());
    }

    // ---------- Other services ----------

    /** Confirmed card of the listing for the printed report (no plate, VIN or card number). */
    public Optional<TiveViews.Printout> printout(UUID listingId) {
        if (listingId == null) {
            return Optional.empty();
        }
        return repository.findConfirmed(listingId).map(card -> {
            TiveData data = data(card);
            TivePolicy.Assessment assessment = TivePolicy.assess(data, settings.policy(), today());
            return new TiveViews.Printout(assessment.outcome(), data.resultText(), data.serviceType(),
                    data.inspectionDate(), data.validUntil(), assessment.valid(), assessment.reinspectionDeadline(),
                    data.odometerKm(), TiveViews.AssessmentView.of(assessment).defects(), data.measurements(),
                    card.getReviewedAt());
        });
    }

    // ---------- Reading ----------

    /**
     * Rules for a text (PDF with text, OCR copy); the AI reading for a photo or a scanned PDF, unless the preview
     * already read it ({@code proposed}), so the AI is not asked twice.
     */
    Reading read(UUID listingId, TiveFileExtractor.Extracted extracted, TiveData proposed) {
        return read(listingId, extracted, proposed, null, null);
    }

    /**
     * {@code proposed} counts as the AI's reading only with the inference and the seal of the server's preview of the
     * same file and the same values; values without it (or changed by the seller) are stored as MANUAL, which the
     * analyst sees.
     */
    Reading read(UUID listingId, TiveFileExtractor.Extracted extracted, TiveData proposed, UUID inferenceId,
                 String token) {
        if (extracted.hasText()) {
            return new Reading(TiveCardParser.parse(extracted.text()), SOURCE_RULES, false, null, null);
        }
        if (proposed != null) {
            TiveData clean = TiveCardParser.clean(proposed);
            boolean sealed = inferenceId != null && token != null && java.security.MessageDigest.isEqual(
                    previewToken(listingId, extracted.content(), inferenceId, clean)
                            .getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                    token.trim().toLowerCase(java.util.Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            return sealed ? new Reading(clean, SOURCE_AI, true, null, inferenceId)
                    : new Reading(clean, SOURCE_MANUAL, false, null, null);
        }
        TiveReaderPort.TiveReading answer = readerPort.read(new TiveReaderPort.Request(listingId, extracted.imagesBase64()));
        if (!answer.ok()) {
            return new Reading(TiveCardParser.parse(null), SOURCE_AI, true, answer.errorCode(), answer.inferenceId());
        }
        List<TiveData.Defect> defects = answer.defects().stream()
                .map(defect -> new TiveData.Defect(defect.code(), defect.group(), defect.description(),
                        TiveRating.parse(defect.rating()).orElse(null)))
                .toList();
        List<TiveData.Measurement> measurements = answer.measurements().stream()
                .map(measurement -> new TiveData.Measurement(measurement.kind(), measurement.value()))
                .toList();
        return new Reading(TiveCardParser.fromFields(answer.fields(), defects, measurements), SOURCE_AI, true, null,
                answer.inferenceId());
    }

    private TiveFileExtractor.Extracted extract(TiveViews.CardInput input) {
        return TiveFileExtractor.extract(input.contentBase64(), settings.maxFileBytes(), settings.maxPdfPages());
    }

    // ---------- Views ----------

    TiveViews.Card view(TiveCard card, TiveViews.Expected expected, boolean withChecks) {
        TiveData data = data(card);
        LocalDate today = today();
        List<TivePolicy.Check> checks = withChecks
                ? TivePolicy.validate(data, policyExpected(expected), settings.policy(), today) : List.of();
        return new TiveViews.Card(card.getId(), card.getListingId(), card.getStatus(), card.getSource(),
                card.getFileName(), card.getContentType(), card.getCreatedAt(), card.getReviewedAt(),
                card.getReviewNote(), card.getStatus() == TiveCardStatus.CONFIRMED, data, TiveViews.CheckView.of(checks),
                TivePolicy.worst(checks), TiveViews.AssessmentView.of(TivePolicy.assess(data, settings.policy(), today)));
    }

    /** The public view: no plate, VIN, card number, file name, note nor checks. */
    TiveViews.Card publicView(TiveCard card) {
        TiveData data = data(card);
        TiveData masked = new TiveData(null, null, null, data.brand(), data.style(), data.model(), data.modelYear(),
                data.previousOdometerKm(), data.odometerKm(), data.inspectionDate(), data.reinspectionDeadline(),
                data.validUntil(), data.defects(), data.measurements(), data.resultText(), data.serviceType(),
                data.station());
        return new TiveViews.Card(card.getId(), card.getListingId(), card.getStatus(), null, null, null, null,
                card.getReviewedAt(), null, true, masked, List.of(), null,
                TiveViews.AssessmentView.of(TivePolicy.assess(masked, settings.policy(), today())));
    }

    /** Confirmed data when confirmed, otherwise what Motoria read. */
    TiveData data(TiveCard card) {
        return readJson(card.getConfirmed() != null ? card.getConfirmed() : card.getExtracted());
    }

    // ---------- Vehicle ----------

    TiveViews.Expected expected(ListingInspectionSnapshot listing) {
        Optional<VehicleSnapshot> vehicle = listing.vehicleId() == null ? Optional.empty()
                : vehicleRegistryPort.findVehicle(listing.vehicleId());
        String brand = listing.brand() != null ? listing.brand()
                : vehicle.flatMap(value -> value.attribute("BRAND")).orElse(null);
        Integer year = listing.modelYear() != null ? listing.modelYear()
                : vehicle.flatMap(value -> value.attribute("YEAR")).map(TiveCardParser::year).orElse(null);
        Integer inspectionKm = inspectionRepository.listCompletedByListing(listing.listingId()).stream()
                .map(Inspection::getOdometerKm).filter(Objects::nonNull).findFirst().orElse(null);
        return new TiveViews.Expected(vehicle.map(VehicleSnapshot::plate).map(TiveCardParser::plate).orElse(null),
                vehicle.flatMap(value -> value.attribute("VIN")).orElse(null), brand,
                vehicle.flatMap(value -> value.attribute("MODEL")).orElse(null), year, listing.mileage(), inspectionKm);
    }

    static TivePolicy.Expected policyExpected(TiveViews.Expected expected) {
        return expected == null ? TivePolicy.Expected.NONE : new TivePolicy.Expected(expected.plate(), expected.vin(),
                expected.brand(), expected.model(), expected.modelYear(), expected.declaredKm(), expected.inspectionKm());
    }

    // ---------- Access ----------

    private ListingInspectionSnapshot ownListing(UUID listingId) {
        ListingInspectionSnapshot listing = listingPort.findForInspection(listingId)
                .orElseThrow(() -> new NotFoundException(InspectionErrorCodes.TIVE_LISTING_NOT_FOUND, "Listing not found"));
        boolean owner = currentUser.optionalId().map(id -> id.equals(listing.sellerId())).orElse(false);
        if (!owner && !currentUser.hasRole(Roles.ADMIN)) {
            throw new ForbiddenOperationException(InspectionErrorCodes.TIVE_ACCESS_DENIED,
                    "Only the seller of the listing uploads its TIVE card");
        }
        if (!listing.isActive()) {
            throw new InvalidStateException(InspectionErrorCodes.TIVE_LISTING_CLOSED, "The listing is closed");
        }
        return listing;
    }

    private void assertNotSeller(TiveCard card) {
        if (currentUser.optionalId().map(id -> id.equals(card.getSellerId())).orElse(false)) {
            throw new ForbiddenOperationException(InspectionErrorCodes.TIVE_ACCESS_DENIED,
                    "The seller cannot review their own TIVE card");
        }
    }

    private TiveCard find(UUID cardId) {
        return repository.findByIdOptional(cardId)
                .orElseThrow(() -> new NotFoundException(InspectionErrorCodes.TIVE_CARD_NOT_FOUND, "TIVE card not found"));
    }

    // ---------- Helpers ----------

    static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    String json(TiveData data) {
        try {
            return objectMapper.writeValueAsString(data);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("The TIVE data could not be written", exception);
        }
    }

    TiveData readJson(String json) {
        if (json == null) {
            return TiveCardParser.parse(null);
        }
        try {
            return objectMapper.readValue(json, TiveData.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("The TIVE data could not be read", exception);
        }
    }

    /** Name of the uploaded file, for display only (never part of the storage key). */
    static String fileName(TiveViews.CardInput input) {
        if (input.fileName() == null) {
            return null;
        }
        String name = input.fileName().replaceAll("[\\p{Cntrl}/\\\\]", "_").trim();
        return name.isEmpty() ? null : name;
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
