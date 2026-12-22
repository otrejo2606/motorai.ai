package ai.motoria.listing.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.port.MileageConsistencyPort;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.port.TrustSealEvidencePort;
import ai.motoria.common.persistence.AuditSubject;
import ai.motoria.common.port.OwnershipMatch;
import ai.motoria.common.port.TrustSealEvidencePort.InspectionSealEvidence;
import ai.motoria.common.port.TrustSealEvidencePort.SuspensionSignals;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.PhotoAnomaly;
import ai.motoria.listing.domain.TrustSeal;
import ai.motoria.listing.domain.TrustSealEvidence;
import ai.motoria.listing.domain.TrustSealPolicy;
import ai.motoria.listing.domain.TrustSealSuspensionReason;
import ai.motoria.listing.dto.MileageReviewRequest;
import ai.motoria.listing.dto.SuspendedTrustSealResponse;
import ai.motoria.listing.exception.ListingInvalidStateException;
import ai.motoria.listing.exception.ListingNotFoundException;
import ai.motoria.listing.repository.ListingRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Refreshes the evidence of the «Motoria Trust Verified» seal of a listing (add-sello-trust-verified, design D3): the
 * registry check of the vehicle, the AI inspection behind a valid certificate and the mechanical review of a partner.
 * When the seal stops being active or is suspended (design D7) the seller is notified once.
 */
@ApplicationScoped
public class TrustSealService {

    static final String REGISTRY_PREFIX = TrustSealSuspensionReason.REGISTRY_PREFIX;
    /** The registry owner is not the seller (and no sale authorization replaces it). */
    static final String REGISTRY_OWNER_MISMATCH = REGISTRY_PREFIX + "OWNER_MISMATCH";
    private static final ZoneId ZONE = ZoneId.of("America/Costa_Rica");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Inject
    ListingRepository listingRepository;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    TrustSealEvidencePort evidencePort;

    @Inject
    NotificationPort notificationPort;

    @Inject
    TrustSealSettings settings;

    /** Mileage «por verificar» of the vehicle report; null in unit tests that do not need it. */
    @Inject
    MileageConsistencyPort mileagePort;

    @Transactional
    public TrustSeal refresh(UUID listingId) {
        Listing listing = listingRepository.findByIdOptional(listingId, LockModeType.PESSIMISTIC_WRITE)
                .orElseThrow(() -> new ListingNotFoundException(listingId));
        return refresh(listing, Instant.now());
    }

    TrustSeal refresh(Listing listing, Instant now) {
        TrustSealEvidence evidence = gather(listing, now);
        boolean suspended = listing.applyTrustSeal(TrustSealPolicy.stamp(evidence, settings.durations()), now);
        TrustSeal seal = listing.trustSeal(now);
        boolean lost = listing.recordTrustSealState(seal);
        if (suspended) {
            // Design D7: the case goes to the «Sellos suspendidos» queue of the backoffice (it lists every listing
            // with an open suspension) and the seller is told once.
            Log.infov("listing.trust_seal.suspended listing={0} reasons={1}", listing.getId(), seal.suspensionReasons());
        }
        if ((suspended || lost) && listing.getStatus() == ListingStatus.PUBLISHED) {
            notifyLost(listing, seal);
        }
        return seal;
    }

    /** Backoffice: a damage appeared after the last review; the seal stays suspended until a newer inspection. */
    @Transactional
    public TrustSeal reportDamage(UUID listingId, String note) {
        Listing listing = listingRepository.findByIdOptional(listingId, LockModeType.PESSIMISTIC_WRITE)
                .orElseThrow(() -> new ListingNotFoundException(listingId));
        Instant now = Instant.now();
        listing.reportTrustSealDamage(note, AuditSubject.current(), now);
        Log.infov("listing.trust_seal.damage_reported listing={0}", listingId);
        return refresh(listing, now);
    }

    /**
     * Backoffice: lifts the open suspension with a note after the professional review (design D7). The codes that
     * suspended it stay visible as observations; a new critical code suspends it again.
     */
    @Transactional
    public TrustSeal lift(UUID listingId, String note) {
        Listing listing = listingRepository.findByIdOptional(listingId, LockModeType.PESSIMISTIC_WRITE)
                .orElseThrow(() -> new ListingNotFoundException(listingId));
        Instant now = Instant.now();
        TrustSeal current = refresh(listing, now);
        if (!current.isSuspended()) {
            throw new ListingInvalidStateException("The trust seal of the listing is not suspended");
        }
        listing.liftTrustSealSuspension(note, AuditSubject.current(), now);
        TrustSeal seal = listing.trustSeal(now);
        listing.recordTrustSealState(seal);
        Log.infov("listing.trust_seal.lifted listing={0} status={1}", listingId, seal.status());
        return seal;
    }

    /**
     * Backoffice: decides about a mileage «por verificar». Accepting the explanation or closing it with a note stops
     * the inconsistency from denying the seal; rejecting the explanation keeps it open.
     */
    @Transactional
    public Listing reviewMileage(UUID listingId, MileageReviewRequest.Decision decision, String note) {
        Listing listing = listingRepository.findByIdOptional(listingId, LockModeType.PESSIMISTIC_WRITE)
                .orElseThrow(() -> new ListingNotFoundException(listingId));
        Instant now = Instant.now();
        String by = AuditSubject.current();
        try {
            switch (decision) {
                case ACCEPT_EXPLANATION -> listing.acceptMileageExplanation(note, by, now);
                case REJECT_EXPLANATION -> listing.rejectMileageExplanation(note, by, now);
                case CLOSE -> listing.closeMileageReview(note, by, now);
            }
        } catch (IllegalStateException | IllegalArgumentException exception) {
            throw new ListingInvalidStateException(exception.getMessage());
        }
        Log.infov("listing.mileage.reviewed listing={0} decision={1}", listingId, decision);
        refresh(listing, now);
        return listing;
    }

    /** Backoffice: the listings with an open suspension, oldest first (the professional review queue). */
    @Transactional
    public PageResponse<SuspendedTrustSealResponse> suspended(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        Instant now = Instant.now();
        List<SuspendedTrustSealResponse> items = listingRepository.trustSealSuspended(safePage, safeSize).stream()
                .map(listing -> SuspendedTrustSealResponse.of(listing, listing.trustSeal(now)))
                .toList();
        return new PageResponse<>(items, safePage, safeSize, listingRepository.countTrustSealSuspended());
    }

    TrustSealEvidence gather(Listing listing, Instant now) {
        Optional<VehicleSnapshot> vehicle = listing.getVehicleId() == null ? Optional.empty()
                : vehicleRegistryPort.findVehicle(listing.getVehicleId());
        Instant registryAt = vehicle.filter(VehicleSnapshot::isRegistryVerified)
                .map(VehicleSnapshot::registryCheckedAt).orElse(null);
        List<String> critical = new ArrayList<>(registryCritical(vehicle.orElse(null)));
        if (listing.getSellerOwnership() == OwnershipMatch.MISMATCH) {
            critical.add(REGISTRY_OWNER_MISMATCH);
        }
        // The AI review counts only behind a certificate valid now: a revoked or expired one takes the seal away.
        InspectionSealEvidence inspections = listing.activeCertificationLevel(now).isPresent()
                ? evidencePort.forListing(listing.getId())
                : InspectionSealEvidence.NONE;
        // Design D7: the critical codes come from the latest inspection of each mode, whatever level it got.
        SuspensionSignals signals = Optional.ofNullable(evidencePort.suspensionSignals(listing.getId()))
                .orElse(SuspensionSignals.NONE);
        if (signals.vinMismatch()) {
            critical.add(TrustSealSuspensionReason.INSPECTION_VIN_MISMATCH);
        }
        if (listing.getPhotos().stream().anyMatch(photo -> photo.getReadingAnomaly() == PhotoAnomaly.VIN_MISMATCH)) {
            critical.add(TrustSealSuspensionReason.LISTING_VIN_MISMATCH);
        }
        signals.mechanicalCritical().forEach(code -> critical.add(TrustSealSuspensionReason.MECHANICAL_PREFIX + code));
        critical.addAll(signals.otherCritical());
        signals.newDamages().forEach(key -> critical.add(TrustSealSuspensionReason.NEW_DAMAGE_PREFIX + key));
        if (listing.trustSealDamageReportPending(signals.latestInspectionAt())) {
            critical.add(TrustSealSuspensionReason.NEW_DAMAGE_REPORTED);
        }
        // An open mileage inconsistency (against the confirmed review card or the history) denies the seal until the
        // analyst closes it; the listing itself stays published.
        if (mileagePort != null && !listing.mileageReviewClosed()) {
            mileagePort.openInconsistency(listing.getId())
                    .ifPresent(reason -> critical.add(TrustSealSuspensionReason.MILEAGE_PREFIX + reason));
        }
        return new TrustSealEvidence(registryAt, inspections.aiInspectedAt(), inspections.mechanicalReviewedAt(),
                critical, inspections.observations());
    }

    /** Liens, seizures, annotations and unresolved collisions of the registry (TransferBlockPolicy) deny the seal. */
    static List<String> registryCritical(VehicleSnapshot vehicle) {
        if (vehicle == null || !vehicle.transferBlocked()) {
            return List.of();
        }
        String reason = vehicle.transferBlockReason();
        if (reason == null || reason.isBlank()) {
            return List.of(REGISTRY_PREFIX + "BLOCKED");
        }
        List<String> codes = new ArrayList<>();
        for (String code : reason.split(",")) {
            if (!code.isBlank()) {
                codes.add(REGISTRY_PREFIX + code.strip());
            }
        }
        return codes;
    }

    private void notifyLost(Listing listing, TrustSeal seal) {
        String vehicle = (Optional.ofNullable(listing.getBrand()).orElse("") + " "
                + Optional.ofNullable(listing.getModel()).orElse("") + " "
                + Optional.ofNullable(listing.getModelYear()).map(String::valueOf).orElse("")).trim().replaceAll("\\s+", " ");
        boolean suspended = seal.isSuspended();
        String title = (suspended ? "Sello Motoria Trust Verified suspendido" : "Su anuncio perdió el sello Motoria Trust Verified")
                + (vehicle.isEmpty() ? "" : ": " + vehicle);
        StringBuilder body = new StringBuilder(suspended ? "Suspendimos el sello porque " : "El sello dejó de mostrarse porque ");
        switch (seal.status()) {
            case SUSPENDED -> body.append(suspensionText(seal.suspensionReasons(), seal.criticalReasons()))
                    .append(". Un profesional revisará el caso; el sello vuelve cuando una nueva revisión lo aclare.");
            case INCOMPLETE -> body.append("ya no están completas las tres revisiones.");
            default -> {
                body.append("venció ");
                List<String> parts = new ArrayList<>();
                expired(parts, "la consulta registral", seal.registry());
                expired(parts, "la inspección con IA", seal.aiInspection());
                expired(parts, "la revisión mecánica", seal.mechanicalReview());
                body.append(parts.isEmpty() ? "una de las revisiones" : String.join(", ", parts)).append('.');
            }
        }
        if (!suspended) {
            body.append(" Puede renovar las revisiones para recuperarlo.");
        }
        notificationPort.notify(listing.getSellerId(), NotificationType.TRUST_SEAL_EXPIRED, cut(title, 160),
                cut(body.toString(), 600), "/my-listings");
        Log.infov("listing.trust_seal.lost listing={0} status={1}", listing.getId(), seal.status());
    }

    static String suspensionText(List<TrustSealSuspensionReason> reasons) {
        return suspensionText(reasons, List.of());
    }

    /**
     * Text of the reasons. A mechanical risk names its source: the workshop, the DEKRA TIVE card (MECHANICAL_TIVE_*
     * codes) or both; without codes it falls back to the workshop.
     */
    static String suspensionText(List<TrustSealSuspensionReason> reasons, List<String> criticalReasons) {
        List<TrustSealSuspensionReason.MechanicalSource> sources =
                TrustSealSuspensionReason.mechanicalSources(criticalReasons);
        List<String> parts = new ArrayList<>();
        for (TrustSealSuspensionReason reason : reasons) {
            if (reason == TrustSealSuspensionReason.MECHANICAL_RISK
                    && sources.contains(TrustSealSuspensionReason.MechanicalSource.TIVE_DEKRA)) {
                parts.add("la tarjeta TIVE de DEKRA reporta un defecto muy grave");
                if (!sources.contains(TrustSealSuspensionReason.MechanicalSource.WORKSHOP)) {
                    continue;
                }
            }
            parts.add(switch (reason) {
                case VIN_MISMATCH -> "el VIN no coincide entre el Registro, el anuncio y la inspección";
                case MECHANICAL_RISK -> "el taller marcó un riesgo mecánico crítico";
                case REGISTRY_IMPEDIMENT -> "el Registro muestra un impedimento";
                case NEW_DAMAGE -> "se reportó un daño nuevo después de la última revisión";
                case CRITICAL_ALERT -> "la inspección tiene una alerta crítica";
                case MILEAGE_INCONSISTENCY -> "el kilometraje declarado no coincide con la tarjeta de revisión técnica"
                        + " o con el historial del vehículo; es un dato por verificar y puede explicarlo desde Mis anuncios";
            });
        }
        return parts.isEmpty() ? "hay una alerta crítica" : String.join("; ", parts);
    }

    private static void expired(List<String> parts, String label, TrustSeal.Review review) {
        if (review.completedAt() != null && !review.current()) {
            parts.add(label + " (" + DATE.format(review.validUntil().atZone(ZONE)) + ")");
        }
    }

    private static String cut(String text, int max) {
        return text.length() > max ? text.substring(0, max - 3) + "..." : text;
    }
}
