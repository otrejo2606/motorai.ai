package ai.motoria.payment.service;

import ai.motoria.payment.repository.ChargeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Audit #2: a charge past its deadline is expired only when its provider answered that there is no payment, and the
 * charges closed in the last hours are still asked about.
 */
class ChargeMaintenanceJobTest {

    private final ChargeMaintenanceJob job = new ChargeMaintenanceJob();
    private final UUID charge = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        job.chargeService = mock(ChargeService.class);
        job.chargeRepository = mock(ChargeRepository.class);
        job.reconciliation = mock(ChargeReconciliation.class);
        job.gateways = mock(PaymentGateways.class);
        job.enabled = true;
        job.reconcileAfter = Duration.ofMinutes(10);
        job.expireUnverifiedAfter = Duration.ofHours(2);
        job.reconcileClosedFor = Duration.ofHours(48);
        job.reconcileClosedEvery = Duration.ofHours(1);
        when(job.gateways.reconcilable()).thenReturn(List.of("cybersource"));
        when(job.chargeRepository.pendingIdsForReconciliation(any(), any(), any(), anyInt())).thenReturn(List.of());
        when(job.chargeRepository.closedIdsForReconciliation(any(), any(), any(), anyInt())).thenReturn(List.of());
        when(job.chargeRepository.refundPendingIds(any(), anyInt(), anyInt())).thenReturn(List.of());
        job.refunds = mock(RefundDispatcher.class);
        when(job.chargeRepository.expiredPendingIds(any(), anyInt())).thenReturn(List.of(charge));
    }

    @Test
    void anOverdueChargeIsNotExpiredWhenTheProviderCouldNotBeAsked() {
        when(job.reconciliation.check(charge, true)).thenReturn(ChargeReconciliation.Result.UNKNOWN);

        job.run();

        verify(job.chargeService, never()).expire(any(), any());
        // Only once it has been overdue for the configured time is it released without the answer.
        verify(job.chargeService).expireUnverified(eq(charge), any(), eq(Duration.ofHours(2)));
    }

    @Test
    void anOverdueChargeExpiresWhenTheProviderAnswersThatThereIsNoPayment() {
        when(job.reconciliation.check(charge, true)).thenReturn(ChargeReconciliation.Result.NOT_PAID);

        job.run();

        verify(job.chargeService).expire(eq(charge), any());
    }

    @Test
    void anOverdueChargeThatWasPaidIsAppliedInsteadOfExpired() {
        when(job.reconciliation.check(charge, true)).thenReturn(ChargeReconciliation.Result.APPLIED);

        job.run();

        verify(job.chargeService, never()).expire(any(), any());
        verify(job.chargeService, never()).expireUnverified(any(), any(), any());
    }

    @Test
    void aChargeOfAProviderWithoutLookupExpiresAsBefore() {
        when(job.reconciliation.check(charge, true)).thenReturn(ChargeReconciliation.Result.NOT_RECONCILABLE);

        job.run();

        verify(job.chargeService).expire(eq(charge), any());
    }

    @Test
    void everyOverdueChargeIsAskedAboutNotOnlyTheFirstFifteen() {
        List<UUID> overdue = new ArrayList<>();
        for (int index = 0; index < 40; index++) {
            overdue.add(UUID.randomUUID());
        }
        when(job.chargeRepository.expiredPendingIds(any(), anyInt())).thenReturn(overdue);
        when(job.reconciliation.check(any(), anyBoolean())).thenReturn(ChargeReconciliation.Result.NOT_PAID);

        job.run();

        verify(job.reconciliation, times(40)).check(any(), eq(true));
        verify(job.chargeService, times(40)).expire(any(), any());
    }

    @Test
    void aProviderThatKeepsFailingIsNotAskedAgainInTheSameRun() {
        List<UUID> overdue = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID());
        when(job.chargeRepository.expiredPendingIds(any(), anyInt())).thenReturn(overdue);
        when(job.reconciliation.check(any(), anyBoolean())).thenReturn(ChargeReconciliation.Result.UNKNOWN);

        job.run();

        verify(job.reconciliation, times(ChargeMaintenanceJob.MAX_FAILED_LOOKUPS)).check(any(), eq(true));
        verify(job.reconciliation, times(2)).check(any(), eq(false));
        verify(job.chargeRepository, never()).closedIdsForReconciliation(any(), any(), any(), anyInt());
    }

    @Test
    void chargesClosedInTheLastHoursAreStillAskedAbout() {
        UUID closed = UUID.randomUUID();
        when(job.chargeRepository.expiredPendingIds(any(), anyInt())).thenReturn(List.of());
        when(job.chargeRepository.closedIdsForReconciliation(eq(List.of("cybersource")), any(), any(), anyInt()))
                .thenReturn(List.of(closed));
        when(job.reconciliation.check(closed, true)).thenReturn(ChargeReconciliation.Result.APPLIED);

        job.run();

        verify(job.reconciliation).check(closed, true);
    }
}
