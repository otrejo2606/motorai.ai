package ai.motoria.common.audit;

import io.agroal.api.AgroalDataSource;
import jakarta.enterprise.inject.Instance;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.Transaction;
import jakarta.transaction.TransactionManager;
import jakarta.transaction.TransactionSynchronizationRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * R2: inside a transaction the audit row is written after it completes, with the real outcome (OK only when it
 * committed); outside a transaction it is written right away; the finished transaction is set aside while writing.
 */
class AuditLogWriterTest {

    private final List<AuditEntry> written = new ArrayList<>();
    private final TransactionSynchronizationRegistry registry = mock(TransactionSynchronizationRegistry.class);
    private final TransactionManager manager = mock(TransactionManager.class);
    private AuditLogWriter writer;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        writer = new AuditLogWriter() {
            @Override
            void insert(AuditEntry entry) {
                written.add(entry);
            }
        };
        writer.enabled = true;
        Instance<AgroalDataSource> dataSource = mock(Instance.class);
        when(dataSource.isResolvable()).thenReturn(true);
        writer.dataSource = dataSource;
        Instance<TransactionSynchronizationRegistry> registries = mock(Instance.class);
        when(registries.isResolvable()).thenReturn(true);
        when(registries.get()).thenReturn(registry);
        writer.synchronizationRegistry = registries;
        Instance<TransactionManager> managers = mock(Instance.class);
        when(managers.isResolvable()).thenReturn(true);
        when(managers.get()).thenReturn(manager);
        writer.transactionManager = managers;
    }

    private static AuditEntry ok() {
        return new AuditEntry(Instant.now(), "admin-1", "ADMIN", "PaymentDesk.refund", null, null, "OK", null);
    }

    @Test
    void anActionWhoseTransactionRollsBackIsRecordedAsFailed() throws Exception {
        when(registry.getTransactionStatus()).thenReturn(Status.STATUS_ACTIVE);

        writer.write(ok());

        assertTrue(written.isEmpty(), "nothing is written before the transaction completes");
        ArgumentCaptor<Synchronization> synchronization = ArgumentCaptor.forClass(Synchronization.class);
        verify(registry).registerInterposedSynchronization(synchronization.capture());
        Transaction finished = mock(Transaction.class);
        when(manager.getTransaction()).thenReturn(finished);
        when(manager.suspend()).thenReturn(finished);

        synchronization.getValue().afterCompletion(Status.STATUS_ROLLEDBACK);

        assertEquals(1, written.size());
        assertEquals("FAIL", written.get(0).outcome());
        assertEquals("ROLLBACK", written.get(0).errorCode());
        // Written with the finished transaction set aside, then given back.
        verify(manager).suspend();
        verify(manager).resume(finished);
    }

    @Test
    void anActionWhoseTransactionCommitsIsRecordedAsOk() {
        when(registry.getTransactionStatus()).thenReturn(Status.STATUS_ACTIVE);

        writer.write(ok());
        ArgumentCaptor<Synchronization> synchronization = ArgumentCaptor.forClass(Synchronization.class);
        verify(registry).registerInterposedSynchronization(synchronization.capture());
        synchronization.getValue().afterCompletion(Status.STATUS_COMMITTED);

        assertEquals("OK", written.get(0).outcome());
        assertNull(written.get(0).errorCode());
    }

    @Test
    void aFailedActionKeepsItsCodeWhenRolledBack() {
        when(registry.getTransactionStatus()).thenReturn(Status.STATUS_ACTIVE);
        AuditEntry failed = new AuditEntry(Instant.now(), "a", null, "X.y", null, null, "FAIL", "CHARGE_NOT_FOUND");

        writer.write(failed);
        ArgumentCaptor<Synchronization> synchronization = ArgumentCaptor.forClass(Synchronization.class);
        verify(registry).registerInterposedSynchronization(synchronization.capture());
        synchronization.getValue().afterCompletion(Status.STATUS_ROLLEDBACK);

        assertEquals("FAIL", written.get(0).outcome());
        assertEquals("CHARGE_NOT_FOUND", written.get(0).errorCode());
    }

    @Test
    void outsideATransactionTheRowIsWrittenRightAway() throws Exception {
        when(registry.getTransactionStatus()).thenReturn(Status.STATUS_NO_TRANSACTION);

        writer.write(ok());

        assertEquals(1, written.size());
        assertEquals("OK", written.get(0).outcome());
        verify(registry, never()).registerInterposedSynchronization(org.mockito.ArgumentMatchers.any());
        verify(manager, never()).suspend();
    }

    @Test
    void aTransactionAlreadyMarkedForRollbackIsRecordedAsFailedRightAway() {
        when(registry.getTransactionStatus()).thenReturn(Status.STATUS_MARKED_ROLLBACK);

        writer.write(ok());

        assertEquals("FAIL", written.get(0).outcome());
        assertEquals("ROLLBACK", written.get(0).errorCode());
    }
}
