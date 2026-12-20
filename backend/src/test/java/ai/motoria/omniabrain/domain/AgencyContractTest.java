package ai.motoria.omniabrain.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-integracion-omniabrain D2: contract transitions that OmniaBrain may report and those rejected. */
class AgencyContractTest {

    private static final Instant T0 = Instant.parse("2026-12-01T00:00:00Z");

    private static AgencyContract.Change change(String ref, AgencyContractStatus status, Instant at) {
        return new AgencyContract.Change(ref, status, "PRO", 50, null, T0.plusSeconds(86400 * 30), at,
                ContractSource.OMNIABRAIN);
    }

    @Test
    void activeAndSuspendedAlternate() {
        AgencyContract contract = AgencyContract.first(UUID.randomUUID(), change("CT-1", AgencyContractStatus.ACTIVE, T0));
        assertTrue(contract.update(change("CT-1", AgencyContractStatus.SUSPENDED, T0.plusSeconds(60))));
        assertEquals(AgencyContractStatus.SUSPENDED, contract.getStatus());
        assertTrue(contract.update(change("CT-1", AgencyContractStatus.ACTIVE, T0.plusSeconds(120))));
        assertEquals(AgencyContractStatus.ACTIVE, contract.getStatus());
    }

    @Test
    void anEndedContractDoesNotComeBackButANewOneActivatesTheAgency() {
        AgencyContract contract = AgencyContract.first(UUID.randomUUID(), change("CT-1", AgencyContractStatus.ENDED, T0));
        assertThrows(IllegalStateException.class,
                () -> contract.update(change("CT-1", AgencyContractStatus.ACTIVE, T0.plusSeconds(60))));
        assertTrue(contract.update(change("CT-2", AgencyContractStatus.ACTIVE, T0.plusSeconds(60))));
        assertEquals("CT-2", contract.getContractRef());
    }

    @Test
    void anotherContractCannotSuspendTheCurrentOne() {
        AgencyContract contract = AgencyContract.first(UUID.randomUUID(), change("CT-1", AgencyContractStatus.ACTIVE, T0));
        assertThrows(IllegalStateException.class,
                () -> contract.update(change("CT-9", AgencyContractStatus.SUSPENDED, T0.plusSeconds(60))));
        assertEquals(AgencyContractStatus.ACTIVE, contract.getStatus());
    }

    @Test
    void anOlderEventIsIgnored() {
        AgencyContract contract = AgencyContract.first(UUID.randomUUID(),
                change("CT-1", AgencyContractStatus.SUSPENDED, T0.plusSeconds(600)));
        assertFalse(contract.update(change("CT-1", AgencyContractStatus.ACTIVE, T0)));
        assertEquals(AgencyContractStatus.SUSPENDED, contract.getStatus());
    }

    @Test
    void invalidDataIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> AgencyContract.validate(null,
                change(" ", AgencyContractStatus.ACTIVE, T0)));
        assertThrows(IllegalArgumentException.class, () -> AgencyContract.validate(null,
                new AgencyContract.Change("CT-1", AgencyContractStatus.ACTIVE, null, -1, null, null, T0,
                        ContractSource.MANUAL)));
    }
}
