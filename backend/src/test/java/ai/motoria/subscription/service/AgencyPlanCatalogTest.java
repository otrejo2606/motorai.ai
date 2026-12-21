package ai.motoria.subscription.service;

import ai.motoria.common.port.AgencyPlanPort;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-plan-maestro-comercial D5: plans come from configuration; a typo skips one entry, never the application. */
class AgencyPlanCatalogTest {

    @Test
    void parsesThePlansOfThePilotInOrder() {
        List<AgencyPlanPort.Plan> plans = AgencyPlanCatalog.parse(
                "AGENCIA-25:25:39, agencia-10:10:19,AGENCIA-50:50:69,AGENCIA-100:100:119", "USD");
        assertEquals(List.of("AGENCIA-10", "AGENCIA-25", "AGENCIA-50", "AGENCIA-100"),
                plans.stream().map(AgencyPlanPort.Plan::code).toList());
        assertEquals(new BigDecimal("39"), plans.get(1).monthlyPrice());
        assertEquals(25, plans.get(1).maxListings());
    }

    @Test
    void invalidEntriesAreSkipped() {
        List<AgencyPlanPort.Plan> plans = AgencyPlanCatalog.parse("A:10:19,B:x:3,C:0:5,:3:3,D:5", "USD");
        assertEquals(1, plans.size());
        assertTrue(AgencyPlanCatalog.parse("", "USD").isEmpty());
    }

    @Test
    void findsAPlanIgnoringCaseAndTellsWhenToQuote() {
        AgencyPlanCatalog catalog = new AgencyPlanCatalog();
        catalog.raw = Optional.of("AGENCIA-10:10:19,AGENCIA-100:100:119");
        catalog.currency = "USD";
        catalog.contactEmail = Optional.of(" ");
        assertEquals(10, catalog.find("agencia-10").orElseThrow().maxListings());
        assertTrue(catalog.find("A LA MEDIDA").isEmpty());
        assertEquals(100, catalog.quoteAbove());
        assertTrue(catalog.contactEmail().isEmpty());
    }
}
