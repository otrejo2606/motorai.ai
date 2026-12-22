package ai.motoria.listing.service;

import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.port.OwnershipMatch;
import ai.motoria.common.port.TrustSealEvidencePort;
import ai.motoria.common.port.TrustSealEvidencePort.InspectionSealEvidence;
import ai.motoria.common.port.TrustSealEvidencePort.SuspensionSignals;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.domain.CertificationLevel;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.domain.PhotoAnomaly;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-sello-trust-verified D7: each reason suspends the seal (a state of its own, not expired nor not obtained), the
 * seller is told once, a documented scratch never suspends it, and it comes back after a review that clears the reason
 * or after the backoffice lifts it with a note.
 */
class TrustSealSuspensionTest {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");
    private static final Instant REVIEWED = NOW.minus(Duration.ofDays(2));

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
        listing.applyCertification(UUID.randomUUID(), UUID.randomUUID(), CertificationLevel.PARTNER_INSPECTED,
                NOW.plus(Duration.ofDays(300)));
        registry(false, null);
        when(inspections.forListing(listing.getId())).thenReturn(new InspectionSealEvidence(REVIEWED, REVIEWED,
                List.of(), List.of()));
        signals(SuspensionSignals.NONE);
    }

    private void registry(boolean blocked, String reason) {
        when(registry.findVehicle(listing.getVehicleId())).thenReturn(Optional.of(new VehicleSnapshot(
                listing.getVehicleId(), "CR", "ABC123", VehicleSnapshot.STATUS_VERIFIED, blocked, reason,
                NOW.minus(Duration.ofDays(1)), List.of())));
    }

    private void signals(SuspensionSignals signals) {
        when(inspections.suspensionSignals(listing.getId())).thenReturn(signals);
    }

    private static SuspensionSignals signals(boolean vin, List<String> mechanical, List<String> other,
                                             List<String> newDamages, Instant latest) {
        return new SuspensionSignals(vin, mechanical, other, newDamages, latest);
    }

    private TrustSeal suspendedFor(TrustSealSuspensionReason reason) {
        TrustSeal seal = service.refresh(listing, NOW);
        assertEquals(TrustSealStatus.SUSPENDED, seal.status());
        assertFalse(seal.isActive());
        assertEquals(List.of(reason), seal.suspensionReasons());
        assertEquals(NOW, seal.suspendedSince());
        assertEquals(NOW, listing.getSealSuspendedAt());
        return seal;
    }

    @Test
    void theSealIsActiveWithoutReasons() {
        assertTrue(service.refresh(listing, NOW).isActive());
    }

    @Test
    void aVinMismatchOfTheInspectionSuspendsTheSeal() {
        signals(signals(true, List.of(), List.of(), List.of(), REVIEWED));

        assertEquals(List.of("ALERT_VIN_MISMATCH"), suspendedFor(TrustSealSuspensionReason.VIN_MISMATCH).criticalReasons());
    }

    @Test
    void aVinMismatchOfTheListingPhotoSuspendsTheSeal() {
        listing.attachPhoto("VIN", UUID.randomUUID(), "https://cdn.example/vin.jpg");
        listing.getPhotos().get(0).recordReadingAnomaly(PhotoAnomaly.VIN_MISMATCH);

        assertEquals(List.of("LISTING_VIN_MISMATCH"), suspendedFor(TrustSealSuspensionReason.VIN_MISMATCH).criticalReasons());
    }

    @Test
    void aCriticalMechanicalRiskOfTheWorkshopSuspendsTheSeal() {
        signals(signals(false, List.of("CHECKLIST_BRAKES"), List.of(), List.of(), REVIEWED));

        assertEquals(List.of("MECHANICAL_CHECKLIST_BRAKES"),
                suspendedFor(TrustSealSuspensionReason.MECHANICAL_RISK).criticalReasons());
    }

    @Test
    void aRegistryImpedimentSuspendsTheSeal() {
        registry(true, "SEIZURE");

        assertEquals(List.of("REGISTRY_SEIZURE"), suspendedFor(TrustSealSuspensionReason.REGISTRY_IMPEDIMENT).criticalReasons());
    }

    @Test
    void anOwnerThatDoesNotMatchIsARegistryImpediment() {
        listing.updateSellerOwnership(OwnershipMatch.MISMATCH);

        assertEquals(List.of("REGISTRY_OWNER_MISMATCH"),
                suspendedFor(TrustSealSuspensionReason.REGISTRY_IMPEDIMENT).criticalReasons());
    }

    @Test
    void aNewDamageOfANewInspectionSuspendsTheSeal() {
        signals(signals(false, List.of(), List.of(), List.of("FRONT_RIGHT_DOOR.DENT"), REVIEWED));

        assertEquals(List.of("NEW_DAMAGE_FRONT_RIGHT_DOOR.DENT"),
                suspendedFor(TrustSealSuspensionReason.NEW_DAMAGE).criticalReasons());
    }

    @Test
    void aDamageReportedByTheBackofficeSuspendsUntilANewerInspection() {
        listing.reportTrustSealDamage("Golpe en la puerta trasera según el comprador", "analyst", NOW.minus(Duration.ofHours(1)));

        assertEquals(List.of("NEW_DAMAGE_REPORTED"), suspendedFor(TrustSealSuspensionReason.NEW_DAMAGE).criticalReasons());

        // An inspection decided after the report reviews it: the report closes and the seal comes back.
        signals(signals(false, List.of(), List.of(), List.of(), NOW.plus(Duration.ofHours(2))));
        TrustSeal seal = service.refresh(listing, NOW.plus(Duration.ofHours(3)));
        assertTrue(seal.isActive());
        assertNull(listing.getSealDamageReportedAt());
        assertNull(listing.getSealSuspendedAt());
    }

    @Test
    void aDocumentedScratchStaysAsAnObservationAndKeepsTheSeal() {
        when(inspections.forListing(listing.getId())).thenReturn(new InspectionSealEvidence(REVIEWED, REVIEWED,
                List.of(), List.of("DAMAGE_MINOR")));

        TrustSeal seal = service.refresh(listing, NOW);

        assertTrue(seal.isActive());
        assertEquals(List.of("DAMAGE_MINOR"), seal.observations());
        assertNull(listing.getSealSuspendedAt());
    }

    @Test
    void aReviewThatClearsTheReasonReactivatesTheSeal() {
        signals(signals(false, List.of("ALERT_STRUCTURAL_DAMAGE"), List.of(), List.of(), REVIEWED));
        suspendedFor(TrustSealSuspensionReason.MECHANICAL_RISK);

        signals(signals(false, List.of(), List.of(), List.of(), NOW.plus(Duration.ofHours(1))));
        TrustSeal seal = service.refresh(listing, NOW.plus(Duration.ofHours(2)));

        assertEquals(TrustSealStatus.ACTIVE, seal.status());
        assertNull(seal.suspendedSince());
        assertNull(listing.getSealSuspendedAt());
    }

    @Test
    void theBackofficeLiftKeepsTheSealUntilAnotherReasonAppears() {
        signals(signals(false, List.of(), List.of(), List.of("HOOD.SCRATCH"), REVIEWED));
        suspendedFor(TrustSealSuspensionReason.NEW_DAMAGE);

        listing.liftTrustSealSuspension("Rayón en el capó documentado con foto", "analyst", NOW);
        TrustSeal lifted = service.refresh(listing, NOW.plus(Duration.ofHours(1)));

        assertTrue(lifted.isActive());
        assertEquals(List.of("NEW_DAMAGE_HOOD.SCRATCH"), lifted.observations());

        registry(true, "PLEDGE");
        TrustSeal again = service.refresh(listing, NOW.plus(Duration.ofHours(2)));
        assertEquals(List.of(TrustSealSuspensionReason.REGISTRY_IMPEDIMENT), again.suspensionReasons());
        assertNotNull(listing.getSealSuspendedAt());
    }

    @Test
    void theSellerIsToldOnceWhenTheSealIsSuspended() {
        assertTrue(service.refresh(listing, NOW).isActive());
        signals(signals(true, List.of(), List.of(), List.of(), REVIEWED));

        service.refresh(listing, NOW.plus(Duration.ofHours(1)));
        service.refresh(listing, NOW.plus(Duration.ofHours(2)));

        verify(notifications, times(1)).notify(eq(listing.getSellerId()), eq(NotificationType.TRUST_SEAL_EXPIRED),
                argThat(title -> title.contains("suspendido")), anyString(), eq("/my-listings"));
    }

    @Test
    void theSuspensionTextNamesEachReason() {
        String text = TrustSealService.suspensionText(List.of(TrustSealSuspensionReason.VIN_MISMATCH,
                TrustSealSuspensionReason.NEW_DAMAGE));

        assertTrue(text.contains("VIN"));
        assertTrue(text.contains("daño nuevo"));
    }

    @Test
    void aMechanicalRiskOfTheTiveCardNamesTheDekraTiveCard() {
        String text = TrustSealService.suspensionText(List.of(TrustSealSuspensionReason.MECHANICAL_RISK),
                List.of("MECHANICAL_TIVE_6.2"));

        assertTrue(text.contains("tarjeta TIVE de DEKRA reporta un defecto muy grave"));
        assertFalse(text.contains("taller"));
    }

    @Test
    void aMechanicalRiskOfTheWorkshopAndTheTiveCardNamesBoth() {
        String text = TrustSealService.suspensionText(List.of(TrustSealSuspensionReason.MECHANICAL_RISK),
                List.of("MECHANICAL_TIVE_6.2", "MECHANICAL_OBD_P0217"));

        assertTrue(text.contains("tarjeta TIVE de DEKRA"));
        assertTrue(text.contains("el taller marcó"));
        assertEquals(List.of(TrustSealSuspensionReason.MechanicalSource.WORKSHOP,
                        TrustSealSuspensionReason.MechanicalSource.TIVE_DEKRA),
                TrustSealSuspensionReason.mechanicalSources(List.of("MECHANICAL_TIVE_6.2", "MECHANICAL_OBD_P0217",
                        "REGISTRY_PLEDGE")));
    }
}
