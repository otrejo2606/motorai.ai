package ai.motoria.coverage.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-respaldo-aliados D3: a strict state machine per product; nothing is covered without the contract. */
class ProductFlowTest {

    private static final Instant NOW = Instant.parse("2026-12-20T15:00:00Z");

    static PartnerRequest request(CoverageProduct product) {
        return PartnerRequest.create("MOT-AB2C3", product, UUID.randomUUID(), UUID.randomUUID(), null, "P:ABC123",
                UUID.randomUUID(), null, null, new VehicleInfo("ABC123", null, "Toyota", "RAV4", 2019, 80000, NOW),
                "2026-12", NOW, Duration.ofDays(30), RequestSource.BUYER);
    }

    static Contract contractFor(PartnerRequest request) {
        return Contract.issue(request.getProduct(), request.getId(), null, request.getBuyerId(),
                request.getPartnerId(), "POL-1", NOW, NOW.plus(Duration.ofDays(365)), "WhatsApp 8888-0000",
                new Contract.Terms(12, null, new BigDecimal("400"), null, "USD", 0, 0, null, null));
    }

    @Test
    void insuranceFollowsItsOwnChainAndIsIssuedOnlyWithThePolicy() {
        PartnerRequest request = request(CoverageProduct.INSURANCE);
        assertEquals(RequestStatus.REQUESTED, request.getStatus());
        request.move(RequestStatus.SENT, null, NOW);
        request.move(RequestStatus.QUOTED, null, NOW);
        assertFalse(request.getStatus().isCovered(), "a pending quote is never coverage");
        assertThrows(IllegalStateException.class, () -> request.move(RequestStatus.ISSUED, null, NOW));
        request.move(RequestStatus.ACCEPTED, null, NOW);
        assertThrows(IllegalStateException.class, () -> request.move(RequestStatus.ISSUED, null, NOW),
                "ISSUED only through the contract");
        request.markCovered(contractFor(request), NOW);
        assertEquals(RequestStatus.ISSUED, request.getStatus());
        assertEquals(new BigDecimal("400"), request.getClosingAmount());
    }

    @Test
    void insuranceRejectsTheStatusesOfOtherProducts() {
        PartnerRequest request = request(CoverageProduct.INSURANCE);
        assertThrows(IllegalStateException.class, () -> request.move(RequestStatus.ELIGIBILITY_CHECK, null, NOW));
        assertThrows(IllegalStateException.class, () -> request.move(RequestStatus.IN_REVIEW, null, NOW));
        assertThrows(IllegalStateException.class, () -> request.move(RequestStatus.QUOTED, null, NOW),
                "no step can be skipped");
        assertFalse(ProductFlow.statuses(CoverageProduct.INSURANCE).contains(RequestStatus.OFFERED));
    }

    @Test
    void warrantyNeedsEligibilityAndTheWrittenDecisionWhenAFailureWasRecorded() {
        PartnerRequest request = request(CoverageProduct.WARRANTY);
        request.recordFailures("ENGINE:ENGINE_LEAKS");
        assertThrows(IllegalStateException.class, () -> request.move(RequestStatus.OFFERED, null, NOW));
        request.move(RequestStatus.ELIGIBILITY_CHECK, null, NOW);
        assertThrows(IllegalStateException.class, () -> request.move(RequestStatus.OFFERED, null, NOW),
                "a leak keeps the warranty in eligibility until the provider decides in writing");
        request.partnerDecision("Cubre motor salvo empaques con fuga registrada");
        request.move(RequestStatus.OFFERED, null, NOW);
        request.move(RequestStatus.ACCEPTED, null, NOW);
        assertThrows(IllegalStateException.class, () -> request.markCovered(contractFor(request(CoverageProduct.WARRANTY)), NOW),
                "the contract of another request does not activate this one");
        request.markCovered(contractFor(request), NOW);
        assertEquals(RequestStatus.ACTIVE, request.getStatus());
    }

    @Test
    void financingMirrorsTheCreditRequestAndEndsDisbursed() {
        PartnerRequest request = request(CoverageProduct.FINANCING);
        assertEquals(RequestStatus.SENT, request.getStatus());
        assertThrows(IllegalStateException.class, () -> request.move(RequestStatus.QUOTED, null, NOW));
        request.move(RequestStatus.PREAPPROVED, null, NOW);
        assertThrows(IllegalStateException.class, () -> request.move(RequestStatus.DISBURSED, null, NOW));
        assertThrows(IllegalStateException.class, () -> request.disburse(BigDecimal.ZERO, "USD", NOW));
        request.disburse(new BigDecimal("15000"), "USD", NOW);
        assertEquals(RequestStatus.DISBURSED, request.getStatus());
        assertThrows(IllegalStateException.class, () -> request.move(RequestStatus.CANCELLED, null, NOW));
    }

    @Test
    void exitsCloseTheRequestAndCoveredPoliciesCanStillBeAnnulled() {
        PartnerRequest declined = request(CoverageProduct.INSURANCE);
        declined.move(RequestStatus.DECLINED_BY_PARTNER, "Fuera de política", NOW);
        assertTrue(declined.getStatus().isExit());
        assertEquals(NOW, declined.getClosedAt());
        assertThrows(IllegalStateException.class, () -> declined.move(RequestStatus.SENT, null, NOW));

        PartnerRequest issued = request(CoverageProduct.INSURANCE);
        issued.move(RequestStatus.SENT, null, NOW);
        issued.move(RequestStatus.QUOTED, null, NOW);
        issued.move(RequestStatus.ACCEPTED, null, NOW);
        issued.markCovered(contractFor(issued), NOW);
        assertThrows(IllegalStateException.class, () -> issued.move(RequestStatus.EXPIRED, null, NOW));
        issued.move(RequestStatus.CANCELLED, "Anulada", NOW);
    }

    @Test
    void aRequestNeedsTheConsentAndSetsTheAttributionWindow() {
        assertThrows(IllegalStateException.class, () -> PartnerRequest.create("MOT-AB2C3", CoverageProduct.INSURANCE,
                UUID.randomUUID(), UUID.randomUUID(), null, "P:X", null, null, null,
                new VehicleInfo(null, null, null, null, null, null, NOW), " ", NOW, Duration.ofDays(30),
                RequestSource.BUYER));
        assertEquals(NOW.plus(Duration.ofDays(30)), request(CoverageProduct.INSURANCE).getAttributionUntil());
    }

    @Test
    void codesUseTheUnambiguousAlphabet() {
        for (int index = 0; index < 50; index++) {
            assertTrue(CoverageCodes.REQUEST.matcher(CoverageCodes.nextRequest()).matches());
            assertTrue(CoverageCodes.CLAIM.matcher(CoverageCodes.nextClaim()).matches());
        }
        assertFalse(CoverageCodes.REQUEST.matcher("MOT-AB0C1").matches());
    }

    @Test
    void contractsNeedNumberStartAndClaimsChannel() {
        PartnerRequest request = request(CoverageProduct.INSURANCE);
        assertThrows(IllegalStateException.class, () -> Contract.issue(CoverageProduct.INSURANCE, request.getId(), null,
                request.getBuyerId(), null, " ", NOW, NOW.plusSeconds(10), "canal", null));
        assertThrows(IllegalStateException.class, () -> Contract.issue(CoverageProduct.INSURANCE, request.getId(), null,
                request.getBuyerId(), null, "POL", NOW, NOW.plusSeconds(10), null, null));
        assertThrows(IllegalArgumentException.class, () -> Contract.issue(CoverageProduct.FINANCING, request.getId(),
                null, request.getBuyerId(), null, "POL", NOW, NOW.plusSeconds(10), "canal", null));
    }
}
