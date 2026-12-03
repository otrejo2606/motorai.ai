package ai.motoria.appointment.service;

import ai.motoria.appointment.domain.Appointment;
import ai.motoria.appointment.domain.AppointmentActor;
import ai.motoria.appointment.domain.TimeSlot;
import ai.motoria.appointment.dto.AppointmentResponse;
import ai.motoria.appointment.repository.SafePointRepository;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserContactSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Privacy before confirmation (add-citas-y-compraventa, design D8, Ley 8968): the buyer does not see the seller's phone
 * or e-mail until Motoria confirms the visit, nor after it is cancelled; the backoffice sees both to coordinate.
 */
class AppointmentViewsTest {

    private static final Instant START = Instant.parse("2026-12-10T16:00:00Z");
    private final UserContactPort contacts = mock(UserContactPort.class);
    private final UUID buyerId = UUID.randomUUID();
    private final UUID sellerId = UUID.randomUUID();
    private AppointmentViews views;

    @BeforeEach
    void setUp() {
        views = new AppointmentViews();
        views.safePointRepository = mock(SafePointRepository.class);
        views.listingSalePort = mock(ListingSalePort.class);
        views.userContactPort = contacts;
        when(views.safePointRepository.findByIdOptional(any())).thenReturn(Optional.empty());
        when(views.listingSalePort.findSale(any())).thenReturn(Optional.empty());
        when(contacts.findContact(sellerId)).thenReturn(Optional.of(
                new UserContactSnapshot(sellerId, "Vendedor de Prueba", "+506 8888-0000", "vendedor@example.com")));
        when(contacts.findContact(buyerId)).thenReturn(Optional.of(
                new UserContactSnapshot(buyerId, "Comprador de Prueba", "+506 8777-0000", "comprador@example.com")));
    }

    @Test
    void theBuyerShouldNotSeeTheSellerContactBeforeConfirmation() {
        Appointment appointment = requested();

        AppointmentResponse response = views.forParty(appointment, buyerId);

        assertEquals(AppointmentViews.BUYER, response.viewerRole());
        assertNull(response.sellerContact(), "no phone nor e-mail while the visit is only requested");
        assertNull(response.buyerContact());
    }

    @Test
    void aProposedRescheduleShouldStillHideTheContact() {
        Appointment appointment = requested();
        appointment.proposeReschedule(new TimeSlot(START.plus(Duration.ofHours(2)), START.plus(Duration.ofHours(3))),
                "operator", Instant.now());

        assertNull(views.forParty(appointment, buyerId).sellerContact());
        assertNull(views.forParty(appointment, sellerId).buyerContact());
    }

    @Test
    void onceConfirmedEachPartyShouldSeeOnlyTheOtherPartyContact() {
        Appointment appointment = requested();
        appointment.confirm("operator", Instant.now());

        AppointmentResponse forBuyer = views.forParty(appointment, buyerId);
        assertNotNull(forBuyer.sellerContact());
        assertEquals("+506 8888-0000", forBuyer.sellerContact().phone());
        assertNull(forBuyer.buyerContact());

        AppointmentResponse forSeller = views.forParty(appointment, sellerId);
        assertEquals(AppointmentViews.SELLER, forSeller.viewerRole());
        assertEquals("comprador@example.com", forSeller.buyerContact().email());
        assertNull(forSeller.sellerContact());
    }

    @Test
    void aCancelledVisitShouldHideTheContactAgain() {
        Appointment appointment = requested();
        appointment.confirm("operator", Instant.now());
        appointment.cancel(AppointmentActor.SELLER, null, sellerId.toString(), Instant.now());

        assertNull(views.forParty(appointment, buyerId).sellerContact());
    }

    @Test
    void theBackofficeShouldSeeBothContactsToCoordinate() {
        AppointmentResponse response = views.forBackoffice(requested());

        assertEquals(AppointmentViews.MOTORIA, response.viewerRole());
        assertNotNull(response.sellerContact());
        assertNotNull(response.buyerContact());
    }

    private Appointment requested() {
        return Appointment.request(UUID.randomUUID(), UUID.randomUUID(), sellerId, buyerId, UUID.randomUUID(),
                new TimeSlot(START, START.plus(Duration.ofHours(1))), buyerId.toString(), Instant.now());
    }
}
