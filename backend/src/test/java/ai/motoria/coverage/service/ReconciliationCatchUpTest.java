package ai.motoria.coverage.service;

import ai.motoria.coverage.domain.Reconciliation;
import ai.motoria.coverage.repository.AgreementRepository;
import ai.motoria.coverage.repository.AttributionEventRepository;
import ai.motoria.coverage.repository.PartnerRepository;
import ai.motoria.coverage.repository.ReconciliationRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Recovery of a missed monthly reconciliation: only the partners without one get a draft. */
class ReconciliationCatchUpTest {

    @Test
    void onlyThePartnersWithoutAReconciliationGetADraft() {
        ReconciliationService service = new ReconciliationService();
        service.reconciliations = mock(ReconciliationRepository.class);
        service.events = mock(AttributionEventRepository.class);
        service.partners = mock(PartnerRepository.class);
        service.agreements = mock(AgreementRepository.class);
        UUID done = UUID.randomUUID();
        UUID missing = UUID.randomUUID();
        Reconciliation existing = mock(Reconciliation.class);
        when(service.events.partnersWithEvents("2026-11")).thenReturn(List.of(done, missing));
        when(service.reconciliations.find(done, "2026-11")).thenReturn(Optional.of(existing));
        when(service.reconciliations.find(missing, "2026-11")).thenReturn(Optional.empty());
        when(service.events.forPeriod(missing, "2026-11")).thenReturn(List.of());

        assertEquals(1, service.generateMissingDrafts("2026-11"));

        verify(service.reconciliations, times(1)).persist(any(Reconciliation.class));
        verify(existing, never()).compute(any(), any());
        verify(service.events, never()).forPeriod(done, "2026-11");
    }
}
