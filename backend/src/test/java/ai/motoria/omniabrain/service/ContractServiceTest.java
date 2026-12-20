package ai.motoria.omniabrain.service;

import ai.motoria.common.port.AgencyEntitlementPort;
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
}
