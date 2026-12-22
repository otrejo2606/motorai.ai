package ai.motoria.common.audit;

import io.agroal.api.AgroalDataSource;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;

/**
 * Writes audit entries to audit.audit_log in a transaction of their own (REQUIRES_NEW): the entry stays even when the
 * audited action fails and its transaction rolls back. A failure to write never breaks the action: it is logged.
 */
@ApplicationScoped
public class AuditLogWriter {

    static final String INSERT = "INSERT INTO audit.audit_log "
            + "(occurred_at, actor, roles, action, resource, client_ip, outcome, error_code) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

    @Inject
    Instance<AgroalDataSource> dataSource;

    /** Off only where there is no database (test profile). */
    @ConfigProperty(name = "motoria.audit.persist.enabled", defaultValue = "true")
    boolean enabled;

    public void write(AuditEntry entry) {
        if (!enabled || !dataSource.isResolvable()) {
            return;
        }
        try {
            QuarkusTransaction.requiringNew().run(() -> insert(entry));
        } catch (RuntimeException exception) {
            Log.errorv("AUDIT not persisted | action={0} | error={1}", entry.action(), exception.toString());
        }
    }

    private void insert(AuditEntry entry) {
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
        } catch (java.sql.SQLException exception) {
            throw new IllegalStateException(exception);
        }
    }

    static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
