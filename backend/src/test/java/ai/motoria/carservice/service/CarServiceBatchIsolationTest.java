package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.PartnerQuote;
import ai.motoria.carservice.domain.QuoteRequest;
import ai.motoria.carservice.domain.QuoteRequestStatus;
import ai.motoria.carservice.domain.ServiceBooking;
import ai.motoria.carservice.repository.PartnerQuoteRepository;
import ai.motoria.carservice.repository.QuoteRequestRepository;
import ai.motoria.carservice.repository.ServiceBookingRepository;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The periodic batches of the car services work element by element: one that fails does not stop (nor, with one
 * transaction per element, undo) the others.
 */
class CarServiceBatchIsolationTest {

    private static final Instant NOW = Instant.parse("2026-12-22T15:00:00Z");

    @Test
    void aQuoteRequestThatFailsDoesNotStopTheOthers() {
        QuoteService service = new QuoteService();
        service.requests = mock(QuoteRequestRepository.class);
        service.quotes = mock(PartnerQuoteRepository.class);
        service.clock = () -> NOW;
        QuoteRequest broken = request();
        QuoteRequest fine = request();
        when(service.requests.openPastDeadline(NOW)).thenReturn(List.of(broken, fine));
        when(service.requests.findById(broken.getId())).thenReturn(broken);
        when(service.requests.findById(fine.getId())).thenReturn(fine);
        when(service.quotes.ofRequest(broken.getId())).thenThrow(new OptimisticLockException("stale"));
        PartnerQuote unanswered = mock(PartnerQuote.class);
        when(service.quotes.ofRequest(fine.getId())).thenReturn(List.of(unanswered));

        assertEquals(1, service.expire());

        verify(fine).close();
        verify(unanswered).notChosen();
        verify(broken, never()).close();
    }

    @Test
    void aRequestThatIsNoLongerOpenIsLeftAlone() {
        QuoteService service = new QuoteService();
        service.requests = mock(QuoteRequestRepository.class);
        service.quotes = mock(PartnerQuoteRepository.class);
        service.clock = () -> NOW;
        QuoteRequest closed = request();
        when(closed.getStatus()).thenReturn(QuoteRequestStatus.CLOSED);
        when(service.requests.openPastDeadline(NOW)).thenReturn(List.of(closed));
        when(service.requests.findById(closed.getId())).thenReturn(closed);

        assertEquals(0, service.expire());

        verify(closed, never()).close();
    }

    @Test
    void aHoldThatFailsDoesNotStopTheOthers() {
        CarServicePayments payments = new CarServicePayments();
        payments.bookings = mock(ServiceBookingRepository.class);
        payments.quoteService = mock(QuoteService.class);
        payments.clock = () -> NOW;
        ServiceBooking broken = booking();
        ServiceBooking fine = booking();
        when(payments.bookings.pendingHeldBefore(NOW)).thenReturn(List.of(broken, fine));
        when(payments.bookings.findById(broken.getId(), LockModeType.PESSIMISTIC_WRITE))
                .thenThrow(new jakarta.persistence.PessimisticLockException("locked"));
        when(payments.bookings.findById(fine.getId(), LockModeType.PESSIMISTIC_WRITE)).thenReturn(fine);

        assertEquals(1, payments.releaseExpiredHolds());

        verify(fine).expire(NOW);
        verify(payments.quoteService).bookingUnpaid(fine);
        verify(broken, never()).expire(NOW);
    }

    private QuoteRequest request() {
        QuoteRequest request = mock(QuoteRequest.class);
        UUID id = UUID.randomUUID();
        when(request.getId()).thenReturn(id);
        when(request.getStatus()).thenReturn(QuoteRequestStatus.OPEN);
        when(request.getRespondBy()).thenReturn(NOW.minusSeconds(3600));
        return request;
    }

    private ServiceBooking booking() {
        ServiceBooking booking = mock(ServiceBooking.class);
        UUID id = UUID.randomUUID();
        when(booking.getId()).thenReturn(id);
        when(booking.getHoldUntil()).thenReturn(NOW.minusSeconds(60));
        when(booking.expire(NOW)).thenReturn(true);
        return booking;
    }
}
