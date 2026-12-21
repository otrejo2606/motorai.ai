package ai.motoria.listing.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * add-sello-trust-verified D2: the seal needs the three reviews current and no critical alert; each review expires on
 * its own; minor observations never deny it.
 */
class TrustSealPolicyTest {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");
    private static final TrustSealPolicy.Durations DURATIONS = new TrustSealPolicy.Durations(Duration.ofDays(7),
            Duration.ofDays(30), Duration.ofDays(30));

    private static TrustSealStamp stamp(Instant registry, Instant ai, Instant mechanical, List<String> critical,
                                        List<String> observations) {
        return TrustSealPolicy.stamp(new TrustSealEvidence(registry, ai, mechanical, critical, observations), DURATIONS);
    }

    private static Instant daysAgo(int days) {
        return NOW.minus(Duration.ofDays(days));
    }

    @Test
    void threeCurrentReviewsWithoutCriticalAlertsGrantTheSeal() {
        TrustSeal seal = TrustSealPolicy.evaluate(stamp(daysAgo(2), daysAgo(10), daysAgo(20), List.of(), List.of()), NOW);

        assertEquals(TrustSealStatus.ACTIVE, seal.status());
        assertTrue(seal.isActive());
        // The first review to expire decides: the registry, 7 days after its check.
        assertEquals(daysAgo(2).plus(Duration.ofDays(7)), seal.validUntil());
        assertTrue(seal.registry().current());
        assertEquals(daysAgo(20).plus(Duration.ofDays(30)), seal.mechanicalReview().validUntil());
    }

    @Test
    void theRegistryCheckExpiresAfterSevenDays() {
        TrustSeal seal = TrustSealPolicy.evaluate(stamp(daysAgo(8), daysAgo(1), daysAgo(1), List.of(), List.of()), NOW);

        assertEquals(TrustSealStatus.EXPIRED, seal.status());
        assertFalse(seal.registry().current());
        assertTrue(seal.aiInspection().current());
        assertNull(seal.validUntil());
    }

    @Test
    void theAiInspectionExpiresAfterThirtyDays() {
        TrustSeal seal = TrustSealPolicy.evaluate(stamp(daysAgo(1), daysAgo(31), daysAgo(1), List.of(), List.of()), NOW);

        assertEquals(TrustSealStatus.EXPIRED, seal.status());
        assertFalse(seal.aiInspection().current());
    }

    @Test
    void theMechanicalReviewExpiresAfterThirtyDays() {
        TrustSeal seal = TrustSealPolicy.evaluate(stamp(daysAgo(1), daysAgo(1), daysAgo(30), List.of(), List.of()), NOW);

        assertEquals(TrustSealStatus.EXPIRED, seal.status());
        assertFalse(seal.mechanicalReview().current());
    }

    @Test
    void theExpiryIsComputedAtReadTime() {
        TrustSealStamp stored = stamp(daysAgo(0), daysAgo(0), daysAgo(0), List.of(), List.of());

        assertTrue(TrustSealPolicy.evaluate(stored, NOW.plus(Duration.ofDays(6))).isActive());
        assertEquals(TrustSealStatus.EXPIRED, TrustSealPolicy.evaluate(stored, NOW.plus(Duration.ofDays(7))).status());
    }

    @Test
    void aMissingReviewLeavesTheSealIncomplete() {
        TrustSeal seal = TrustSealPolicy.evaluate(stamp(daysAgo(1), daysAgo(1), null, List.of(), List.of()), NOW);

        assertEquals(TrustSealStatus.INCOMPLETE, seal.status());
        assertNull(seal.mechanicalReview().completedAt());
        assertNull(seal.mechanicalReview().validUntil());
        assertEquals(TrustSealStatus.INCOMPLETE, TrustSealPolicy.evaluate(null, NOW).status());
    }

    @Test
    void aCriticalAlertSuspendsTheSealEvenWithCurrentReviews() {
        TrustSeal seal = TrustSealPolicy.evaluate(stamp(daysAgo(1), daysAgo(1), daysAgo(1),
                List.of("REGISTRY_PLEDGE", "ALERT_VIN_MISMATCH"), List.of()), NOW);

        assertEquals(TrustSealStatus.SUSPENDED, seal.status());
        assertEquals(List.of("ALERT_VIN_MISMATCH", "REGISTRY_PLEDGE"), seal.criticalReasons());
        assertEquals(List.of(TrustSealSuspensionReason.VIN_MISMATCH, TrustSealSuspensionReason.REGISTRY_IMPEDIMENT),
                seal.suspensionReasons());
        assertNull(seal.validUntil());
    }

    @Test
    void theSuspensionComesBeforeAMissingOrExpiredReview() {
        TrustSeal seal = TrustSealPolicy.evaluate(stamp(null, daysAgo(40), null, List.of("MECHANICAL_DAMAGE_SEVERE"),
                List.of()), NOW);

        assertEquals(TrustSealStatus.SUSPENDED, seal.status());
        assertEquals(List.of(TrustSealSuspensionReason.MECHANICAL_RISK), seal.suspensionReasons());
    }

    @Test
    void eachCriticalCodeBelongsToOneReason() {
        assertEquals(TrustSealSuspensionReason.VIN_MISMATCH, TrustSealSuspensionReason.of("LISTING_VIN_MISMATCH"));
        assertEquals(TrustSealSuspensionReason.VIN_MISMATCH, TrustSealSuspensionReason.of("ALERT_VIN_MISMATCH"));
        assertEquals(TrustSealSuspensionReason.MECHANICAL_RISK, TrustSealSuspensionReason.of("MECHANICAL_CHECKLIST_BRAKES"));
        assertEquals(TrustSealSuspensionReason.REGISTRY_IMPEDIMENT, TrustSealSuspensionReason.of("REGISTRY_OWNER_MISMATCH"));
        assertEquals(TrustSealSuspensionReason.NEW_DAMAGE, TrustSealSuspensionReason.of("NEW_DAMAGE_REPORTED"));
        assertEquals(TrustSealSuspensionReason.NEW_DAMAGE, TrustSealSuspensionReason.of("NEW_DAMAGE_HOOD.DENT"));
        assertEquals(TrustSealSuspensionReason.CRITICAL_ALERT, TrustSealSuspensionReason.of("ALERT_PHOTO_REUSED"));
    }

    @Test
    void liftedCodesStayVisibleAsObservationsAndDoNotSuspend() {
        TrustSeal seal = TrustSealPolicy.evaluate(stamp(daysAgo(1), daysAgo(1), daysAgo(1),
                List.of("NEW_DAMAGE_FRONT_RIGHT_DOOR.SCRATCH"), List.of("DAMAGE_MINOR")),
                List.of("NEW_DAMAGE_FRONT_RIGHT_DOOR.SCRATCH"), null, NOW);

        assertTrue(seal.isActive());
        assertEquals(List.of(), seal.criticalReasons());
        assertEquals(List.of("DAMAGE_MINOR", "NEW_DAMAGE_FRONT_RIGHT_DOOR.SCRATCH"), seal.observations());
    }

    @Test
    void theListingOpensTheSuspensionOnceAndClosesItWhenAReviewClearsIt() {
        Listing listing = Listing.create(java.util.UUID.randomUUID(), java.util.UUID.randomUUID(), "CR",
                ListingCategory.CAR, "Title", "Description", java.math.BigDecimal.valueOf(1000), "CRC", 1000);

        assertTrue(listing.applyTrustSeal(stamp(daysAgo(1), daysAgo(1), daysAgo(1), List.of("REGISTRY_PLEDGE"),
                List.of()), NOW));
        assertEquals(NOW, listing.getSealSuspendedAt());
        assertEquals(List.of(TrustSealSuspensionReason.REGISTRY_IMPEDIMENT), listing.getSealSuspensionReasons());
        Instant later = NOW.plus(Duration.ofHours(1));
        // Still suspended: not opened again, the start date is kept, a second reason is added.
        assertFalse(listing.applyTrustSeal(stamp(daysAgo(1), daysAgo(1), daysAgo(1),
                List.of("REGISTRY_PLEDGE", "ALERT_VIN_MISMATCH"), List.of()), later));
        assertEquals(NOW, listing.getSealSuspendedAt());
        assertEquals(NOW, listing.trustSeal(later).suspendedSince());
        assertEquals(2, listing.getSealSuspensionReasons().size());

        assertFalse(listing.applyTrustSeal(stamp(daysAgo(0), daysAgo(1), daysAgo(1), List.of(), List.of()), later));
        assertNull(listing.getSealSuspendedAt());
        assertTrue(listing.trustSeal(later).isActive());
    }

    @Test
    void theBackofficeLiftsTheSuspensionWithANoteAndANewCodeSuspendsAgain() {
        Listing listing = Listing.create(java.util.UUID.randomUUID(), java.util.UUID.randomUUID(), "CR",
                ListingCategory.CAR, "Title", "Description", java.math.BigDecimal.valueOf(1000), "CRC", 1000);
        listing.applyTrustSeal(stamp(daysAgo(1), daysAgo(1), daysAgo(1), List.of("NEW_DAMAGE_HOOD.SCRATCH"), List.of()), NOW);
        assertThrows(IllegalArgumentException.class, () -> listing.liftTrustSealSuspension(" ", "analyst", NOW));

        listing.liftTrustSealSuspension("Rayón documentado con foto", "analyst", NOW);

        assertTrue(listing.trustSeal(NOW).isActive());
        assertEquals("Rayón documentado con foto", listing.getSealLiftNote());
        assertEquals(List.of("NEW_DAMAGE_HOOD.SCRATCH"), listing.trustSeal(NOW).observations());
        // The same evidence on the next refresh keeps it lifted; a new critical code suspends it again.
        assertFalse(listing.applyTrustSeal(stamp(daysAgo(1), daysAgo(1), daysAgo(1), List.of("NEW_DAMAGE_HOOD.SCRATCH"),
                List.of()), NOW));
        assertTrue(listing.trustSeal(NOW).isActive());
        assertTrue(listing.applyTrustSeal(stamp(daysAgo(1), daysAgo(1), daysAgo(1),
                List.of("NEW_DAMAGE_HOOD.SCRATCH", "MECHANICAL_ALERT_STRUCTURAL_DAMAGE"), List.of()), NOW));
        assertEquals(List.of(TrustSealSuspensionReason.MECHANICAL_RISK), listing.trustSeal(NOW).suspensionReasons());
    }

    @Test
    void minorObservationsAreKeptNextToAnActiveSeal() {
        TrustSeal seal = TrustSealPolicy.evaluate(stamp(daysAgo(1), daysAgo(1), daysAgo(1), List.of(),
                List.of("DAMAGE_MINOR", "ALERT_COLOR_MISMATCH", "DAMAGE_MINOR")), NOW);

        assertTrue(seal.isActive());
        assertEquals(List.of("ALERT_COLOR_MISMATCH", "DAMAGE_MINOR"), seal.observations());
    }

    @Test
    void theListingStoresTheStampAndDetectsTheLoss() {
        Listing listing = Listing.create(java.util.UUID.randomUUID(), java.util.UUID.randomUUID(), "CR",
                ListingCategory.CAR, "Title", "Description", java.math.BigDecimal.valueOf(1000), "CRC", 1000);
        listing.applyTrustSeal(stamp(daysAgo(1), daysAgo(1), daysAgo(1), List.of(), List.of("DAMAGE_MINOR")), NOW);
        TrustSeal active = listing.trustSeal(NOW);

        assertTrue(active.isActive());
        assertFalse(listing.recordTrustSealState(active));
        assertEquals(active.validUntil(), listing.getSealGrantedUntil());
        assertEquals(List.of("DAMAGE_MINOR"), listing.trustSealStamp().observations());

        TrustSeal later = listing.trustSeal(NOW.plus(Duration.ofDays(10)));
        assertTrue(listing.recordTrustSealState(later));
        assertNull(listing.getSealGrantedUntil());
        // Notified once: the next evaluation does not report the loss again.
        assertFalse(listing.recordTrustSealState(later));
    }

    @Test
    void validitiesMustBePositive() {
        assertThrows(IllegalArgumentException.class,
                () -> new TrustSealPolicy.Durations(Duration.ZERO, Duration.ofDays(1), Duration.ofDays(1)));
    }
}
