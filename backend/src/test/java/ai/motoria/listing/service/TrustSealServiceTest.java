package ai.motoria.listing.service;

import ai.motoria.common.port.MileageConsistencyPort;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.port.TrustSealEvidencePort;
import ai.motoria.common.port.TrustSealEvidencePort.InspectionSealEvidence;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.domain.CertificationLevel;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.domain.TrustSeal;
import ai.motoria.listing.domain.TrustSealStatus;
import ai.motoria.listing.domain.TrustSealSuspensionReason;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * add-sello-trust-verified D3: the evidence comes from the vehicle registry and the inspections behind a valid
 * certificate; a registry impediment is critical; the seller is notified once when the seal lapses.
 */
class TrustSealServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");

    private final VehicleRegistryPort registry = mock(VehicleRegistryPort.class);
    private final TrustSealEvidencePort inspections = mock(TrustSealEvidencePort.class);
    private final NotificationPort notifications = mock(NotificationPort.class);
    private TrustSealService service;
    private Listing listing;

    @BeforeEach
    void setUp() {
        service = new TrustSealService();
        service.vehicleRegistryPort = registry;
        service.evidencePort = inspections;
        service.notificationPort = notifications;
        TrustSealSettings settings = new TrustSealSettings();
        settings.registryValidity = Duration.ofDays(7);
        settings.aiValidity = Duration.ofDays(30);
        settings.mechanicalValidity = Duration.ofDays(30);
        service.settings = settings;
        listing = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, "Title",
                "Description", BigDecimal.valueOf(10_000_000), "CRC", 50_000);
        listing.submitForReview();
        listing.publish();
    }

    private void vehicle(Instant checkedAt, boolean blocked, String reason) {
        when(registry.findVehicle(listing.getVehicleId())).thenReturn(Optional.of(new VehicleSnapshot(
                listing.getVehicleId(), "CR", "ABC123", VehicleSnapshot.STATUS_VERIFIED, blocked, reason, checkedAt,
                List.of())));
    }

    private void certified(Instant validUntil) {
        listing.applyCertification(UUID.randomUUID(), UUID.randomUUID(), CertificationLevel.PARTNER_INSPECTED, validUntil);
    }

    @Test
    void currentReviewsGrantTheSeal() {
        vehicle(NOW.minus(Duration.ofDays(1)), false, null);
        certified(NOW.plus(Duration.ofDays(300)));
        when(inspections.forListing(listing.getId())).thenReturn(new InspectionSealEvidence(
                NOW.minus(Duration.ofDays(2)), NOW.minus(Duration.ofDays(2)), List.of(), List.of("ALERT_COLOR_MISMATCH")));

        TrustSeal seal = service.refresh(listing, NOW);

        assertEquals(TrustSealStatus.ACTIVE, seal.status());
        assertEquals(List.of("ALERT_COLOR_MISMATCH"), seal.observations());
        verifyNoInteractions(notifications);
    }

    @Test
    void aRegistryImpedimentIsCritical() {
        vehicle(NOW.minus(Duration.ofDays(1)), true, "PLEDGE,SEIZURE");
        certified(NOW.plus(Duration.ofDays(300)));
        when(inspections.forListing(listing.getId())).thenReturn(new InspectionSealEvidence(
                NOW.minus(Duration.ofDays(2)), NOW.minus(Duration.ofDays(2)), List.of(), List.of()));

        TrustSeal seal = service.refresh(listing, NOW);

        assertEquals(TrustSealStatus.SUSPENDED, seal.status());
        assertEquals(List.of("REGISTRY_PLEDGE", "REGISTRY_SEIZURE"), seal.criticalReasons());
        assertEquals(List.of(TrustSealSuspensionReason.REGISTRY_IMPEDIMENT), seal.suspensionReasons());
    }

    @Test
    void withoutAValidCertificateTheInspectionsDoNotCount() {
        vehicle(NOW.minus(Duration.ofDays(1)), false, null);

        TrustSeal seal = service.refresh(listing, NOW);

        assertEquals(TrustSealStatus.INCOMPLETE, seal.status());
        verify(inspections, never()).forListing(any());
    }

    @Test
    void theSellerIsNotifiedOnceWhenTheSealLapses() {
        vehicle(NOW.minus(Duration.ofDays(1)), false, null);
        certified(NOW.plus(Duration.ofDays(300)));
        when(inspections.forListing(listing.getId())).thenReturn(new InspectionSealEvidence(
                NOW.minus(Duration.ofDays(2)), NOW.minus(Duration.ofDays(2)), List.of(), List.of()));
        assertTrue(service.refresh(listing, NOW).isActive());

        Instant later = NOW.plus(Duration.ofDays(7));
        assertEquals(TrustSealStatus.EXPIRED, service.refresh(listing, later).status());
        service.refresh(listing, later.plus(Duration.ofHours(1)));

        verify(notifications).notify(eq(listing.getSellerId()), eq(NotificationType.TRUST_SEAL_EXPIRED), anyString(),
                anyString(), eq("/my-listings"));
    }

    @Test
    void registryCodesComeFromTheTransferBlockReason() {
        assertEquals(List.of(), TrustSealService.registryCritical(null));
        assertEquals(List.of("REGISTRY_BLOCKED"), TrustSealService.registryCritical(new VehicleSnapshot(UUID.randomUUID(),
                "CR", "ABC123", VehicleSnapshot.STATUS_VERIFIED, true, null, NOW, List.of())));
    }

    // ---------- Kilometraje por verificar ----------

    private void allReviewsCurrent() {
        vehicle(NOW.minus(Duration.ofDays(1)), false, null);
        certified(NOW.plus(Duration.ofDays(300)));
        when(inspections.forListing(listing.getId())).thenReturn(new InspectionSealEvidence(
                NOW.minus(Duration.ofDays(2)), NOW.minus(Duration.ofDays(2)), List.of(), List.of()));
    }

    @Test
    void anOpenMileageInconsistencyDeniesTheSealAndTellsTheSellerOnce() {
        allReviewsCurrent();
        MileageConsistencyPort mileage = mock(MileageConsistencyPort.class);
        when(mileage.openInconsistency(listing.getId())).thenReturn(Optional.of("REVIEW_DECLARED_BELOW"));
        service.mileagePort = mileage;

        TrustSeal seal = service.refresh(listing, NOW);

        assertEquals(TrustSealStatus.SUSPENDED, seal.status());
        assertEquals(List.of("MILEAGE_REVIEW_DECLARED_BELOW"), seal.criticalReasons());
        assertEquals(List.of(TrustSealSuspensionReason.MILEAGE_INCONSISTENCY), seal.suspensionReasons());
        verify(notifications).notify(eq(listing.getSellerId()), eq(NotificationType.TRUST_SEAL_EXPIRED), anyString(),
                org.mockito.ArgumentMatchers.contains("kilometraje declarado"), eq("/my-listings"));

        service.refresh(listing, NOW.plusSeconds(60));
        verify(notifications, org.mockito.Mockito.times(1)).notify(any(), any(), anyString(), anyString(), anyString());
    }

    @Test
    void theAnalystClosesTheInconsistencyAndTheSealComesBack() {
        allReviewsCurrent();
        MileageConsistencyPort mileage = mock(MileageConsistencyPort.class);
        when(mileage.openInconsistency(listing.getId())).thenReturn(Optional.of("HISTORY_INCONSISTENCY"));
        service.mileagePort = mileage;
        assertEquals(TrustSealStatus.SUSPENDED, service.refresh(listing, NOW).status());

        listing.explainMileage("Se cambió el tablero en 2025; adjunto la factura del taller.", NOW);
        assertEquals(TrustSealStatus.SUSPENDED, service.refresh(listing, NOW).status(), "explaining does not close it");
        listing.acceptMileageExplanation(null, "analista", NOW);

        TrustSeal seal = service.refresh(listing, NOW);

        assertEquals(TrustSealStatus.ACTIVE, seal.status());
        assertTrue(listing.mileageExplanationAccepted());
    }

    @Test
    void changingTheDeclaredMileageReopensAClosedInconsistency() {
        allReviewsCurrent();
        MileageConsistencyPort mileage = mock(MileageConsistencyPort.class);
        when(mileage.openInconsistency(listing.getId())).thenReturn(Optional.of("REVIEW_DECLARED_BELOW"));
        service.mileagePort = mileage;
        listing.closeMileageReview("Odómetro visto en la cita: coincide con lo declarado.", "analista", NOW);
        assertEquals(TrustSealStatus.ACTIVE, service.refresh(listing, NOW).status());

        listing.updateDeclaredData("Title", "Description", BigDecimal.valueOf(10_000_000), "CRC", 40_000, null, null,
                null, false);

        assertEquals(TrustSealStatus.SUSPENDED, service.refresh(listing, NOW).status());
    }

    @Test
    void aRejectedExplanationKeepsTheInconsistencyOpenAndIsNeverPublic() {
        listing.explainMileage("El odómetro se reinició solo en la batería.", NOW);
        listing.rejectMileageExplanation("No hay respaldo.", "analista", NOW);

        assertEquals(false, listing.mileageReviewClosed());
        assertEquals(false, listing.mileageExplanationAccepted());
        assertEquals(null, ai.motoria.listing.dto.ListingMileageReviewResponse.of(listing, false));
        assertEquals("El odómetro se reinició solo en la batería.",
                ai.motoria.listing.dto.ListingMileageReviewResponse.of(listing, true).explanation());
    }

    @Test
    void thePublicOnlyLearnsThatAnExplanationWasAccepted() {
        listing.explainMileage("Se cambió el tablero en 2025; adjunto la factura del taller.", NOW);
        assertEquals(null, ai.motoria.listing.dto.ListingMileageReviewResponse.of(listing, false));
        listing.acceptMileageExplanation("Factura revisada.", "analista", NOW);

        var view = ai.motoria.listing.dto.ListingMileageReviewResponse.of(listing, false);

        assertEquals(ai.motoria.listing.domain.MileageExplanationStatus.ACCEPTED, view.explanationStatus());
        assertEquals(null, view.explanation());
        assertEquals(null, view.note());
    }
}
