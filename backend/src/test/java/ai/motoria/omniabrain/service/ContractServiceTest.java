package ai.motoria.omniabrain.service;

import ai.motoria.common.port.AgencyEntitlementPort;
import ai.motoria.common.port.AgencyPlanPort;
import ai.motoria.omniabrain.domain.AgencyContract;
import ai.motoria.omniabrain.domain.AgencyContractStatus;
import ai.motoria.omniabrain.domain.ContractSource;
import ai.motoria.omniabrain.domain.LogDirection;
import ai.motoria.omniabrain.repository.AgencyContractRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-integracion-omniabrain D2: the rights of an agency follow its contract; disabled, nothing is restricted. */
class ContractServiceTest {

    private ContractService service;
    private AgencyContractRepository repository;
    private final UUID dealer = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ContractService();
        repository = mock(AgencyContractRepository.class);
        service.repository = repository;
        service.settings = TestSettings.of(true, "manual");
        service.log = mock(IntegrationLog.class);
    }

    private static AgencyContract.Change change(AgencyContractStatus status, Integer max) {
        return new AgencyContract.Change("CT-1", status, "PRO", max, null, Instant.parse("2027-01-01T00:00:00Z"),
                Instant.now(), ContractSource.OMNIABRAIN);
    }

    @Test
    void suspendedAgencyCannotPublishNewListings() {
        when(repository.findByIdOptional(dealer)).thenReturn(Optional.of(AgencyContract.first(dealer,
                change(AgencyContractStatus.SUSPENDED, 10))));
        AgencyEntitlementPort.Entitlement entitlement = service.find(dealer).orElseThrow();
        assertFalse(entitlement.canPublishNew());
        assertEquals(Instant.parse("2027-01-01T00:00:00Z"), entitlement.periodEnd());
    }

    @Test
    void activeAgencyPublishesWithinItsPlan() {
        when(repository.findByIdOptional(dealer)).thenReturn(Optional.of(AgencyContract.first(dealer,
                change(AgencyContractStatus.ACTIVE, 2))));
        AgencyEntitlementPort.Entitlement entitlement = service.find(dealer).orElseThrow();
        assertTrue(entitlement.canPublishNew());
        assertTrue(entitlement.withinLimit(1));
        assertFalse(entitlement.withinLimit(2));
    }

    @Test
    void disabledIntegrationRestrictsNothing() {
        service.settings.enabled = false;
        assertTrue(service.find(dealer).isEmpty());
        verify(repository, never()).findByIdOptional(any());
    }

    @Test
    void firstContractIsStoredAndAnInvalidTransitionIsRejected() {
        when(repository.lock(dealer)).thenReturn(Optional.empty());
        assertTrue(service.apply(dealer, change(AgencyContractStatus.ENDED, null), LogDirection.INBOUND, "e1"));
        verify(repository).persist(any(AgencyContract.class));
        AgencyContract ended = AgencyContract.first(dealer, change(AgencyContractStatus.ENDED, null));
        when(repository.lock(dealer)).thenReturn(Optional.of(ended));
        assertThrows(IllegalStateException.class,
                () -> service.apply(dealer, change(AgencyContractStatus.ACTIVE, null), LogDirection.INBOUND, "e2"));
    }

    /** add-plan-maestro-comercial D5: a configured plan fixes the listing limit; a quoted plan keeps the given one. */
    @Test
    void theConfiguredPlanDefinesTheListingLimit() {
        AgencyPlanPort plans = () -> java.util.List.of(new AgencyPlanPort.Plan("AGENCIA-25", 25,
                new java.math.BigDecimal("39"), "USD"));
        service.plans = plans;
        AgencyContract.Change planned = new AgencyContract.Change("CT-1", AgencyContractStatus.ACTIVE, "agencia-25", 3,
                null, null, Instant.now(), ContractSource.MANUAL);
        AgencyContract.Change applied = service.withPlanLimit(planned);
        assertEquals(25, applied.maxListings());
        assertEquals("AGENCIA-25", applied.plan());
        AgencyContract.Change quoted = new AgencyContract.Change("CT-2", AgencyContractStatus.ACTIVE, "A LA MEDIDA",
                180, null, null, Instant.now(), ContractSource.MANUAL);
        assertEquals(180, service.withPlanLimit(quoted).maxListings());

        when(repository.lock(dealer)).thenReturn(Optional.empty());
        assertTrue(service.apply(dealer, planned, LogDirection.OPERATOR, null));
        org.mockito.ArgumentCaptor<AgencyContract> stored = org.mockito.ArgumentCaptor.forClass(AgencyContract.class);
        verify(repository).persist(stored.capture());
        assertEquals(25, stored.getValue().getMaxListings());
        assertEquals(new java.math.BigDecimal("39"), service.plan(stored.getValue()).orElseThrow().monthlyPrice());
    }
}
