package ai.motoria.highend.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-gama-alta-coleccion: segment options, collection approval, reservations and the specialist's data. */
class HighEndDomainTest {

    @Test
    void premiumOptionsOnlyApplyToAPremiumOrCollectionListing() {
        ListingSegment segment = ListingSegment.create(UUID.randomUUID(), UUID.randomUUID());
        segment.changeOptions(true, true);
        assertFalse(segment.effectivePriceOnRequest());
        assertFalse(segment.effectiveVerifiedBuyersOnly());

        segment.applyDecision(new SegmentRuleSet.Decision(true, EnumSet.of(SegmentReason.MAKE), "BMW"), Instant.now());
        assertTrue(segment.effectivePriceOnRequest());
        assertTrue(segment.effectiveVerifiedBuyersOnly());
        assertEquals(List.of("MAKE"), segment.getReasons());
    }

    @Test
    void aCollectionMarkWaitsForTheBackoffice() {
        ListingSegment segment = ListingSegment.create(UUID.randomUUID(), UUID.randomUUID());
        assertThrows(IllegalStateException.class, () -> segment.reviewCollection(true, null, "bo", Instant.now()));
        segment.markCollection();
        assertEquals(CollectionStatus.PENDING, segment.getCollectionStatus());
        assertFalse(segment.isCollection());
        assertThrows(IllegalArgumentException.class, () -> segment.reviewCollection(false, " ", "bo", Instant.now()));
        segment.reviewCollection(true, null, "bo", Instant.now());
        assertTrue(segment.isCollection());
        assertTrue(segment.premium());
        segment.markCollection(false, segment.getCollectionModelYear());
        assertEquals(CollectionStatus.APPROVED, segment.getCollectionStatus(), "saving the same data keeps the approval");
        segment.markCollection(true, segment.getCollectionModelYear());
        assertEquals(CollectionStatus.PENDING, segment.getCollectionStatus(),
                "a change of the declaration goes back to the backoffice");
        assertNull(segment.getCollectionReviewedAt());
        segment.unmarkCollection();
        assertFalse(segment.isCollection());
    }

    @Test
    void aChangeOfTheModelYearSendsAnApprovedMarkBackToReview() {
        ListingSegment segment = ListingSegment.create(UUID.randomUUID(), UUID.randomUUID());
        segment.markCollection(true, 1978);
        segment.reviewCollection(true, null, "bo", Instant.now());
        segment.markCollection(false, 1975);
        assertEquals(CollectionStatus.PENDING, segment.getCollectionStatus(), "the year declared changed");

        segment.reviewCollection(true, null, "bo", Instant.now());
        assertFalse(segment.checkModelYear(1975));
        assertEquals(CollectionStatus.APPROVED, segment.getCollectionStatus());
        assertTrue(segment.checkModelYear(1990), "the listing's year was edited after the approval");
        assertEquals(CollectionStatus.PENDING, segment.getCollectionStatus());
        assertFalse(segment.isCollection());
    }

    @Test
    void aManualDecisionNeedsAReason() {
        ListingSegment segment = ListingSegment.create(UUID.randomUUID(), UUID.randomUUID());
        assertThrows(IllegalArgumentException.class,
                () -> segment.override(SegmentOverride.INCLUDE, "", "bo", Instant.now()));
        segment.override(SegmentOverride.EXCLUDE, "Réplica, no es gama alta", "bo", Instant.now());
        assertEquals(SegmentOverride.EXCLUDE, segment.getOverride());
        segment.override(null, null, "bo", Instant.now());
        assertEquals(null, segment.getOverrideReason());
    }

    @Test
    void aPaidDepositReservesTheListingForItsDaysThenWaitsForADecision() {
        Reservation reservation = Reservation.open(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                new BigDecimal("1000"), "USD", 7);
        Instant now = Instant.parse("2026-12-22T15:00:00Z");
        assertThrows(IllegalStateException.class, () -> reservation.refund("x", "admin", now), "not paid yet");
        UUID charge = UUID.randomUUID();
        assertTrue(reservation.markPaid(charge, now));
        assertFalse(reservation.markPaid(charge, now), "paid only once");
        assertEquals(now.plus(Duration.ofDays(7)), reservation.getReservedUntil());
        assertTrue(reservation.reservesOn(now.plus(Duration.ofDays(6))));
        assertFalse(reservation.expireIfDue(now.plus(Duration.ofDays(6))));
        assertTrue(reservation.expireIfDue(now.plus(Duration.ofDays(7))));
        assertEquals(ReservationStatus.EXPIRED, reservation.getStatus());
        assertFalse(reservation.reservesOn(now.plus(Duration.ofDays(7))));
        assertThrows(IllegalArgumentException.class, () -> reservation.refund(" ", "admin", now));
        reservation.refund("El carro no coincide con el informe del especialista", "admin", now);
        assertEquals(ReservationStatus.REFUNDED, reservation.getStatus());
        assertThrows(IllegalStateException.class, () -> reservation.apply("otra", "admin", now));
    }

    @Test
    void anUnpaidReservationIsCancelled() {
        Reservation reservation = Reservation.open(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                new BigDecimal("500000"), "CRC", 7);
        reservation.cancelUnpaid();
        assertEquals(ReservationStatus.CANCELLED, reservation.getStatus());
        assertFalse(reservation.markPaid(UUID.randomUUID(), Instant.now()));
    }

    @Test
    void theDepositFollowsTheCurrencyOfTheListing() {
        SegmentSettings settings = SegmentSettings.defaults();
        assertEquals(new SegmentSettings.Deposit(new BigDecimal("500000"), "CRC"), settings.depositFor("CRC"));
        assertEquals(new SegmentSettings.Deposit(new BigDecimal("1000"), "USD"), settings.depositFor("USD"));
        assertEquals(25, settings.getCollectionMinAgeYears());
        assertEquals(7, settings.getReservationDays());
    }

    @Test
    void anAppraisalStaysInsideItsRangeAndAnInspectionHasAValidity() {
        assertThrows(IllegalArgumentException.class, () -> SpecialistAppraisal.record(UUID.randomUUID(),
                new BigDecimal("32000000"), new BigDecimal("24000000"), new BigDecimal("31000000"), "CRC",
                LocalDate.now(), null, "Taller", null));
        ExtendedInspection inspection = ExtendedInspection.record(UUID.randomUUID(), InspectionKind.SPECIALIST, null,
                "Clásicos del Valle (ficticio)", LocalDate.of(2026, 12, 1), 120, null, null,
                List.of(new ExtendedInspection.Item("Fuga menor en el diferencial", ItemOutcome.WARN, null)));
        assertTrue(inspection.currentOn(LocalDate.of(2026, 12, 22), 180));
        assertFalse(inspection.currentOn(LocalDate.of(2027, 7, 1), 180));
        assertEquals(ItemOutcome.WARN, inspection.itemList().get(0).outcome());
    }

    @Test
    void documentsAreShownOnlyOnceChecked() {
        CollectionDocument document = CollectionDocument.declare(UUID.randomUUID(), DocumentKind.RESTORATION_INVOICES,
                "Facturas de restauración (2019)", null);
        assertFalse(document.getStatus().accepted());
        assertThrows(IllegalArgumentException.class,
                () -> document.review(DocumentStatus.REJECTED, null, "bo", Instant.now()));
        document.review(DocumentStatus.VERIFIED, null, "bo", Instant.now());
        assertTrue(document.getStatus().accepted());
    }
}
