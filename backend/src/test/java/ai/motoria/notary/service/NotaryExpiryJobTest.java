package ai.motoria.notary.service;

import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.event.NotaryEventProducer;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** One notary per transaction: a notary whose event cannot be queued does not undo the marks of the others. */
class NotaryExpiryJobTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 22);
    private static final Instant NOW = Instant.parse("2026-12-22T12:15:00Z");

    @Test
    void aNotaryThatFailsDoesNotStopTheOthers() {
        NotaryExpiryJob job = new NotaryExpiryJob();
        job.applicationRepository = mock(NotaryApplicationRepository.class);
        job.events = mock(NotaryEventProducer.class);
        NotaryApplication broken = notary();
        NotaryApplication fine = notary();
        when(job.applicationRepository.listActiveLapsedNotMarked(TODAY)).thenReturn(List.of(broken, fine));
        when(job.applicationRepository.findById(broken.getId())).thenReturn(broken);
        when(job.applicationRepository.findById(fine.getId())).thenReturn(fine);
        doThrow(new IllegalStateException("outbox")).when(job.events).credentialsLapsed(eq(broken), any());

        assertEquals(1, job.markLapsed(TODAY, NOW));

        verify(job.events).credentialsLapsed(eq(fine), any());
    }

    private NotaryApplication notary() {
        NotaryApplication application = mock(NotaryApplication.class);
        UUID id = UUID.randomUUID();
        when(application.getId()).thenReturn(id);
        when(application.refreshLapse(TODAY, NOW)).thenReturn(true);
        return application;
    }
}
