package ai.motoria.common.audit;

import io.agroal.api.AgroalDataSource;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.SystemException;
import jakarta.transaction.Transaction;
import jakarta.transaction.TransactionManager;
import jakarta.transaction.TransactionSynchronizationRegistry;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;

/**
 * Writes audit entries to audit.audit_log with the real outcome of the action (R2). Inside a transaction the row is
 * written after it completes (an interposed synchronization, afterCompletion): OK only when it committed, FAIL (error
 * code of the action, or ROLLBACK) when it rolled back. Outside a transaction the row is written right away. The row
 * is written with one autocommit connection, with the finished transaction set aside: the action's own connection is
 * not held twice and a rolled back transaction cannot take the row with it. A failure to write never breaks the
 * action: it is logged.
 */
@ApplicationScoped
public class AuditLogWriter {

    static final String INSERT = "INSERT INTO audit.audit_log "
            + "(occurred_at, actor, roles, action, resource, client_ip, outcome, error_code) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

    @Inject
    Instance<AgroalDataSource> dataSource;

    @Inject
    Instance<TransactionSynchronizationRegistry> synchronizationRegistry;

    @Inject
    Instance<TransactionManager> transactionManager;

    /** Off only where there is no database (test profile). */
    @ConfigProperty(name = "motoria.audit.persist.enabled", defaultValue = "true")
    boolean enabled;

    public void write(AuditEntry entry) {
        if (!enabled || !dataSource.isResolvable()) {
            return;
        }
        int status = transactionStatus();
        if (status == Status.STATUS_ACTIVE) {
            try {
                synchronizationRegistry.get().registerInterposedSynchronization(new Synchronization() {
                    @Override
                    public void beforeCompletion() {
                        // The outcome is only known after the commit or the rollback.
                    }

                    @Override
                    public void afterCompletion(int completion) {
                        persist(completion == Status.STATUS_COMMITTED ? entry : entry.rolledBack());
                    }
                });
                return;
            } catch (RuntimeException exception) {
                Log.debugv("AUDIT synchronization not registered | action={0} | error={1}", entry.action(),
                        exception.toString());
            }
        }
        boolean doomed = status == Status.STATUS_MARKED_ROLLBACK || status == Status.STATUS_ROLLEDBACK
                || status == Status.STATUS_ROLLING_BACK;
        persist(doomed ? entry.rolledBack() : entry);
    }

    private int transactionStatus() {
        try {
            return synchronizationRegistry.isResolvable() ? synchronizationRegistry.get().getTransactionStatus()
                    : Status.STATUS_NO_TRANSACTION;
        } catch (RuntimeException exception) {
            return Status.STATUS_NO_TRANSACTION;
        }
    }

    /** Writes the row with the current transaction (if any, even finished) set aside, then gives it back. */
    void persist(AuditEntry entry) {
        Transaction suspended = null;
        try {
            suspended = suspend();
            insert(entry);
        } catch (RuntimeException exception) {
            Log.errorv("AUDIT not persisted | action={0} | error={1}", entry.action(), exception.toString());
        } finally {
            resume(suspended);
        }
    }

    private Transaction suspend() {
        if (!transactionManager.isResolvable()) {
            return null;
        }
        try {
            TransactionManager manager = transactionManager.get();
            return manager.getTransaction() == null ? null : manager.suspend();
        } catch (SystemException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void resume(Transaction suspended) {
        if (suspended == null) {
            return;
        }
        try {
            transactionManager.get().resume(suspended);
        } catch (Exception exception) {
            Log.debugv("AUDIT transaction not resumed | error={0}", exception.toString());
        }
    }

    void insert(AuditEntry entry) {
        try (Connection connection = dataSource.get().getConnection();
             PreparedStatement statement = connection.prepareStatement(INSERT)) {
            statement.setTimestamp(1, Timestamp.from(entry.occurredAt()));
            statement.setString(2, truncate(entry.actor(), 64));
            statement.setString(3, truncate(entry.roles(), 255));
            statement.setString(4, truncate(entry.action(), 200));
            statement.setString(5, truncate(entry.resource(), 1000));
            statement.setString(6, truncate(entry.clientIp(), 64));
            statement.setString(7, entry.outcome());
            statement.setString(8, truncate(entry.errorCode(), 80));
            statement.executeUpdate();
            if (!connection.getAutoCommit()) {
                connection.commit();
            }
        } catch (java.sql.SQLException exception) {
            throw new IllegalStateException(exception);
        }
    }

    static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
