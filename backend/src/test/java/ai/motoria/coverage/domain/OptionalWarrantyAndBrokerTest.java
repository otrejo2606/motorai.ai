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

/**
 * add-respaldo-aliados D12 and D13 in the domain: a policy is in force only with its document and verified dates, a
 * broker serves insurance, and only a warranty request carries a plan and the motorhome scope.
 */
class OptionalWarrantyAndBrokerTest {

    private static final Instant NOW = Instant.parse("2026-12-21T12:00:00Z");

    private static PartnerRequest request(CoverageProduct product) {
        return PartnerRequest.create("MOT-AB2C3", product, UUID.randomUUID(), UUID.randomUUID(), null, "P:ABC", null,
                null, null, new VehicleInfo("ABC", null, null, null, null, null, NOW), "2026-12", NOW,
                Duration.ofDays(30), null);
    }

    @Test
    void aPolicyIsInForceOnlyWithItsDocumentAndVerifiedDates() {
        Contract policy = Contract.issue(CoverageProduct.INSURANCE, UUID.randomUUID(), null, UUID.randomUUID(), null,
                "POL-1", NOW, NOW.plus(Duration.ofDays(365)), "800-SEGUROS", null);
        assertTrue(policy.coversAt(NOW.plusSeconds(1)));
        assertFalse(policy.inForceAt(NOW.plusSeconds(1)), "number and dates alone are not enough");
        policy.document("https://aseguradora.demo/pol-1.pdf", null);
        assertFalse(policy.inForceAt(NOW.plusSeconds(1)), "dates not verified yet");
        policy.document("https://aseguradora.demo/pol-1.pdf", NOW);
        assertTrue(policy.inForceAt(NOW.plusSeconds(1)));
        assertThrows(IllegalArgumentException.class, () -> policy.document("javascript:alert(1)", NOW));
        Contract warranty = Contract.issue(CoverageProduct.WARRANTY, UUID.randomUUID(), null, UUID.randomUUID(), null,
                "GAR-1", NOW, NOW.plus(Duration.ofDays(90)), "WhatsApp", null);
        assertTrue(warranty.inForceAt(NOW.plusSeconds(1)), "a warranty keeps its number, start and channel rule");
    }

    @Test
    void aBrokerServesInsuranceOnly() {
        Partner broker = Partner.create("Corredora Demo (ficticia)", PartnerType.INSURANCE_BROKER);
        broker.license("SC-DEMO-00");
        assertTrue(broker.serves(CoverageProduct.INSURANCE));
        assertFalse(broker.serves(CoverageProduct.WARRANTY));
        assertFalse(broker.serves(CoverageProduct.FINANCING));
        assertEquals("SC-DEMO-00", broker.getLicense());
        assertThrows(IllegalArgumentException.class, () -> broker.license("X".repeat(61)));
        broker.setActive(false);
        assertFalse(broker.serves(CoverageProduct.INSURANCE));
    }

    @Test
    void onlyAWarrantyRequestCarriesAPlanAndTheMotorhomeScope() {
        PartnerRequest warranty = request(CoverageProduct.WARRANTY);
        warranty.requestPlan(12, new BigDecimal("349"), "USD");
        warranty.rvScope(RvScope.CHASSIS_ENGINE);
        assertEquals(12, warranty.getRequestedPlanMonths());
        assertEquals(new BigDecimal("349"), warranty.getRequestedPrice());
        assertEquals(RvScope.CHASSIS_ENGINE, warranty.getRvScope());
        assertThrows(IllegalArgumentException.class, () -> warranty.requestPlan(0, null, null));
        PartnerRequest insurance = request(CoverageProduct.INSURANCE);
        assertThrows(IllegalStateException.class, () -> insurance.requestPlan(3, new BigDecimal("99"), "USD"));
        assertThrows(IllegalStateException.class, () -> insurance.rvScope(RvScope.CHASSIS_ENGINE));
        insurance.origin(RequestOrigin.MI_GARAJE);
        assertEquals(RequestOrigin.MI_GARAJE, insurance.getOrigin());
    }
}
