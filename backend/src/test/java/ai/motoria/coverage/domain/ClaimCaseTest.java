package ai.motoria.coverage.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-respaldo-aliados D4: claims on an active warranty, rejections with reason, one review, preexisting, target times. */
class ClaimCaseTest {

    private static final Instant START = Instant.parse("2026-10-01T15:00:00Z");
    private static final Instant NOW = Instant.parse("2026-12-20T15:00:00Z");
    private static final ClaimSla SLA = ClaimSla.defaults();
    private static final UUID BUYER = UUID.randomUUID();

    static Contract warranty(String failures) {
        Contract contract = Contract.issue(CoverageProduct.WARRANTY, null, UUID.randomUUID(), BUYER, null, "COL-1",
                START, START.plus(Duration.ofDays(180)), "WhatsApp 8888-0000",
                new Contract.Terms(3, EnumSet.of(ClaimComponent.ENGINE, ClaimComponent.TRANSMISSION), null,
                        new BigDecimal("1500"), "USD", 30, 1000, 80000, null));
        contract.describeVehicle(UUID.randomUUID(), "Toyota RAV4 2019", failures);
        return contract;
    }

    static ClaimCase claim(Contract contract, ClaimComponent component) {
        return ClaimCase.report("MOT-A-AB2C3", contract, BUYER, component, "Ruido fuerte en el motor al acelerar",
                85000, List.of(), NOW, SLA);
    }

    @Test
    void onlyAnActiveWarrantyOfTheBuyerAcceptsAClaim() {
        Contract contract = warranty(null);
        assertThrows(IllegalStateException.class, () -> ClaimCase.report("MOT-A-AB2C3", contract, UUID.randomUUID(),
                ClaimComponent.ENGINE, "Ruido fuerte en el motor", 85000, List.of(), NOW, SLA));
        assertThrows(IllegalStateException.class, () -> ClaimCase.report("MOT-A-AB2C3", contract, BUYER,
                ClaimComponent.ENGINE, "Ruido fuerte en el motor", 85000, List.of(), START.plus(Duration.ofDays(200)), SLA),
                "an ended warranty");
        contract.cancel();
        assertThrows(IllegalStateException.class, () -> claim(contract, ClaimComponent.ENGINE));
    }

    @Test
    void theAutomaticCheckFlagsWaitingPeriodComponentAndKilometers() {
        Contract contract = warranty(null);
        ClaimCase covered = claim(contract, ClaimComponent.ENGINE);
        assertEquals(List.of(), covered.coverageWarnings());
        assertEquals(ClaimStatus.REPORTED, covered.getStatus());
        assertEquals(NOW.plus(Duration.ofHours(1)), covered.getStatusDueAt());
        ClaimCase brakes = claim(contract, ClaimComponent.BRAKES);
        assertTrue(brakes.coverageWarnings().contains("COMPONENT_NOT_COVERED"));
        ClaimCase early = ClaimCase.report("MOT-A-AB2C4", contract, BUYER, ClaimComponent.ENGINE,
                "Ruido fuerte en el motor", 80500, List.of(), START.plus(Duration.ofDays(10)), SLA);
        assertTrue(early.coverageWarnings().containsAll(List.of("WAITING_PERIOD_DAYS", "WAITING_PERIOD_KM")));
    }

    @Test
    void followsTheMachineUntilThePaymentToTheWorkshop() {
        ClaimCase claim = claim(warranty(null), ClaimComponent.ENGINE);
        assertThrows(IllegalStateException.class, () -> claim.move(ClaimStatus.PAID, null, NOW, SLA),
                "no jump from REPORTED to PAID");
        claim.move(ClaimStatus.IN_REVIEW, null, NOW, SLA);
        assertEquals(NOW.plus(Duration.ofHours(4)), claim.getStatusDueAt());
        claim.move(ClaimStatus.DIAGNOSIS, new ClaimCase.Decision(null, null, null, null, "Taller Demo", null), NOW, SLA);
        assertEquals(NOW.plus(Duration.ofHours(48)), claim.getStatusDueAt());
        claim.move(ClaimStatus.QUOTED, null, NOW, SLA);
        assertEquals(NOW.plus(Duration.ofHours(24)), claim.getStatusDueAt());
        claim.move(ClaimStatus.AUTHORIZED, new ClaimCase.Decision("Aprobado", null, new BigDecimal("900"),
                new BigDecimal("100"), null, null), NOW, SLA);
        assertNull(claim.getStatusDueAt(), "no target after the decision");
        claim.move(ClaimStatus.IN_REPAIR, null, NOW, SLA);
        claim.move(ClaimStatus.REPAIRED, null, NOW, SLA);
        claim.move(ClaimStatus.PAID, null, NOW, SLA);
        claim.move(ClaimStatus.CLOSED, null, NOW, SLA);
        assertEquals(NOW, claim.getClosedAt());
        assertEquals("Taller Demo", claim.getWorkshop());
    }

    @Test
    void aRejectionNeedsReasonAndClauseAndCanBeReviewedOnce() {
        ClaimCase claim = claim(warranty(null), ClaimComponent.ENGINE);
        claim.move(ClaimStatus.IN_REVIEW, null, NOW, SLA);
        assertThrows(IllegalStateException.class, () -> claim.move(ClaimStatus.REJECTED,
                new ClaimCase.Decision("Desgaste normal", null, null, null, null, null), NOW, SLA));
        claim.move(ClaimStatus.REJECTED, new ClaimCase.Decision("Desgaste normal", "Cláusula 7.2", null, null, null,
                null), NOW, SLA);
        assertTrue(claim.reviewAvailable());
        assertThrows(IllegalStateException.class, () -> claim.move(ClaimStatus.IN_REVIEW, null, NOW, SLA),
                "the operator cannot reopen it: only the buyer's review");
        claim.requestReview(NOW, SLA);
        assertEquals(ClaimStatus.IN_REVIEW, claim.getStatus());
        claim.move(ClaimStatus.REJECTED, new ClaimCase.Decision("Se mantiene", "Cláusula 7.2", null, null, null, null),
                NOW, SLA);
        assertFalse(claim.reviewAvailable());
        assertThrows(IllegalStateException.class, () -> claim.requestReview(NOW, SLA), "only one review");
    }

    @Test
    void aFailureRecordedAtTheSaleMakesTheClaimPreexisting() {
        Contract contract = warranty("ENGINE:ENGINE_LEAKS,BRAKES:BRAKES");
        ClaimCase engine = claim(contract, ClaimComponent.ENGINE);
        assertTrue(engine.isPreexisting());
        assertFalse(claim(contract, ClaimComponent.TRANSMISSION).isPreexisting());
        engine.move(ClaimStatus.IN_REVIEW, null, NOW, SLA);
        engine.move(ClaimStatus.DIAGNOSIS, null, NOW, SLA);
        engine.move(ClaimStatus.QUOTED, null, NOW, SLA);
        assertThrows(IllegalStateException.class, () -> engine.move(ClaimStatus.AUTHORIZED, null, NOW, SLA),
                "goes on only with the provider's written authorization");
        engine.move(ClaimStatus.AUTHORIZED, new ClaimCase.Decision(null, null, null, null, null,
                "El proveedor cubre la bomba de agua, no la fuga registrada"), NOW, SLA);
        assertEquals(ClaimStatus.AUTHORIZED, engine.getStatus());
    }

    @Test
    void aCaseBeyondItsTargetIsFlaggedOnceAndTheFlagResetsWithTheNextStatus() {
        ClaimCase claim = claim(warranty(null), ClaimComponent.ENGINE);
        claim.move(ClaimStatus.IN_REVIEW, null, NOW, SLA);
        assertFalse(claim.markOverdueIfLate(NOW.plus(Duration.ofHours(3))));
        Instant late = NOW.plus(Duration.ofHours(5));
        assertTrue(claim.isLate(late));
        assertTrue(claim.markOverdueIfLate(late));
        assertFalse(claim.markOverdueIfLate(late.plusSeconds(60)), "escalated only once per status");
        assertEquals(late, claim.getEscalatedAt());
        claim.move(ClaimStatus.DIAGNOSIS, null, late, SLA);
        assertFalse(claim.isOverdue());
        assertNull(claim.getEscalatedAt());
    }

    @Test
    void preexistingPolicyParsesTheRecordedFailures() {
        String recorded = PreexistingPolicy.format(List.of(new PreexistingPolicy.Failure("ENGINE", "ENGINE_LEAKS"),
                new PreexistingPolicy.Failure("ENGINE", "ENGINE_LEAKS")));
        assertEquals("ENGINE:ENGINE_LEAKS", recorded);
        assertNull(PreexistingPolicy.format(List.of()));
        assertTrue(PreexistingPolicy.isPreexisting(recorded, ClaimComponent.ENGINE));
        assertFalse(PreexistingPolicy.isPreexisting(null, ClaimComponent.ENGINE));
    }
}
