package ai.motoria.highend.service;

import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.port.ListingContactGatePort;
import ai.motoria.common.port.ListingContactGates;
import ai.motoria.common.port.UserIdentityPort;
import ai.motoria.common.port.UserIdentitySnapshot;
import ai.motoria.highend.domain.ListingSegment;
import ai.motoria.highend.repository.ListingSegmentRepository;
import jakarta.enterprise.inject.Instance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * «Solo compradores verificados» (B1): beyond WhatsApp, a public question, a visit, a credit request and a transfer
 * request on such a listing need a buyer with a verified identity (LEVEL_2 or more).
 */
class VerifiedBuyersGateTest {

    private final ListingSegmentRepository segments = mock(ListingSegmentRepository.class);
    private final UserIdentityPort identities = mock(UserIdentityPort.class);
    private final UUID closedListing = UUID.randomUUID();
    private final UUID openListing = UUID.randomUUID();
    private final UUID verified = UUID.randomUUID();
    private final UUID declared = UUID.randomUUID();
    private ListingContactGates gates;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        ListingSegment closed = mock(ListingSegment.class);
        when(closed.effectiveVerifiedBuyersOnly()).thenReturn(true);
        when(segments.findByIdOptional(closedListing)).thenReturn(Optional.of(closed));
        when(segments.findByIdOptional(openListing)).thenReturn(Optional.empty());
        when(identities.findIdentity(verified)).thenReturn(Optional.of(new UserIdentitySnapshot(verified, 2, "h", "CR")));
        when(identities.findIdentity(declared)).thenReturn(Optional.of(new UserIdentitySnapshot(declared, 1, "h", "CR")));

        BuyerGuard guard = new BuyerGuard();
        guard.identities = identities;
        ListingContactGateAdapter adapter = new ListingContactGateAdapter();
        adapter.segments = segments;
        adapter.buyerGuard = guard;

        Instance<ListingContactGatePort> instance = mock(Instance.class);
        when(instance.iterator()).thenAnswer(invocation -> List.<ListingContactGatePort>of(adapter).iterator());
        gates = new ListingContactGates();
        Field field = ListingContactGates.class.getDeclaredField("gates");
        field.setAccessible(true);
        field.set(gates, instance);
    }

    @Test
    void anUnverifiedBuyerCannotReachTheSellerOfAClosedListing() {
        ForbiddenOperationException closed = assertThrows(ForbiddenOperationException.class,
                () -> gates.requireBuyerAllowed(closedListing, declared));
        assertEquals(ListingContactGatePort.VERIFIED_BUYERS_ONLY, closed.getCode());
        assertThrows(ForbiddenOperationException.class, () -> gates.requireBuyerAllowed(closedListing, null));
    }

    @Test
    void aVerifiedBuyerOrAnOpenListingIsAllowed() {
        assertDoesNotThrow(() -> gates.requireBuyerAllowed(closedListing, verified));
        assertDoesNotThrow(() -> gates.requireBuyerAllowed(openListing, declared));
    }
}
