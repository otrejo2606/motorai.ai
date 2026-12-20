package ai.motoria.listing.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.port.TrustSealEvidencePort;
import ai.motoria.common.port.TrustSealEvidencePort.InspectionSealEvidence;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.TrustSeal;
import ai.motoria.listing.domain.TrustSealEvidence;
import ai.motoria.listing.domain.TrustSealPolicy;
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
 * When the seal stops being active the seller is notified once.
 */
@ApplicationScoped
public class TrustSealService {

    static final String REGISTRY_PREFIX = "REGISTRY_";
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

    @Transactional
    public TrustSeal refresh(UUID listingId) {
        Listing listing = listingRepository.findByIdOptional(listingId, LockModeType.PESSIMISTIC_WRITE)
                .orElseThrow(() -> new ListingNotFoundException(listingId));
        return refresh(listing, Instant.now());
    }

    TrustSeal refresh(Listing listing, Instant now) {
        TrustSealEvidence evidence = gather(listing, now);
        listing.applyTrustSeal(TrustSealPolicy.stamp(evidence, settings.durations()), now);
        TrustSeal seal = listing.trustSeal(now);
        if (listing.recordTrustSealState(seal) && listing.getStatus() == ListingStatus.PUBLISHED) {
            notifyLost(listing, seal);
        }
        return seal;
    }

    TrustSealEvidence gather(Listing listing, Instant now) {
        Optional<VehicleSnapshot> vehicle = listing.getVehicleId() == null ? Optional.empty()
                : vehicleRegistryPort.findVehicle(listing.getVehicleId());
        Instant registryAt = vehicle.filter(VehicleSnapshot::isRegistryVerified)
                .map(VehicleSnapshot::registryCheckedAt).orElse(null);
        List<String> critical = new ArrayList<>(registryCritical(vehicle.orElse(null)));
        // The AI review counts only behind a certificate valid now: a revoked or expired one takes the seal away.
        InspectionSealEvidence inspections = listing.activeCertificationLevel(now).isPresent()
                ? evidencePort.forListing(listing.getId())
                : InspectionSealEvidence.NONE;
        critical.addAll(inspections.criticalReasons());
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
        String title = "Su anuncio perdió el sello Motoria Trust Verified"
                + (vehicle.isEmpty() ? "" : ": " + vehicle);
        StringBuilder body = new StringBuilder("El sello dejó de mostrarse porque ");
        switch (seal.status()) {
            case BLOCKED -> body.append("se registró una alerta crítica en el registro o en la inspección.");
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
        body.append(" Puede renovar las revisiones para recuperarlo.");
        notificationPort.notify(listing.getSellerId(), NotificationType.TRUST_SEAL_EXPIRED, cut(title, 160),
                cut(body.toString(), 600), "/my-listings");
        Log.infov("listing.trust_seal.lost listing={0} status={1}", listing.getId(), seal.status());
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
