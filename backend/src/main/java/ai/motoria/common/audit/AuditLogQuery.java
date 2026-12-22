package ai.motoria.common.audit;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.DependencyUnavailableException;
import io.agroal.api.AgroalDataSource;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Read side of audit.audit_log for the backoffice (ADMIN): newest first, optional filters. */
@ApplicationScoped
public class AuditLogQuery {

    public record Row(long id, java.time.Instant occurredAt, String actor, String roles, String action, String resource,
                      String clientIp, String outcome, String errorCode) {
    }

    @Inject
    Instance<AgroalDataSource> dataSource;

    public PageResponse<Row> search(String actor, String action, String outcome, int page, int size) {
        int safeSize = Math.min(Math.max(1, size), 100);
        int safePage = Math.max(0, page);
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (actor != null && !actor.isBlank()) {
            where.append(" AND actor = ?");
            args.add(actor.trim());
        }
        if (action != null && !action.isBlank()) {
            where.append(" AND action ILIKE ? ESCAPE '\\'");
            args.add("%" + action.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
        }
        if ("OK".equals(outcome) || "FAIL".equals(outcome)) {
            where.append(" AND outcome = ?");
            args.add(outcome);
        }
        if (!dataSource.isResolvable()) {
            throw new DependencyUnavailableException("AUDIT_LOG_UNAVAILABLE", "The audit log is not available");
        }
        try (Connection connection = dataSource.get().getConnection()) {
            long total;
            try (PreparedStatement count = connection.prepareStatement("SELECT count(*) FROM audit.audit_log" + where)) {
                bind(count, args);
                try (ResultSet rows = count.executeQuery()) {
                    rows.next();
                    total = rows.getLong(1);
                }
            }
            List<Row> items = new ArrayList<>();
            try (PreparedStatement select = connection.prepareStatement("SELECT id, occurred_at, actor, roles, action, "
                    + "resource, client_ip, outcome, error_code FROM audit.audit_log" + where
                    + " ORDER BY occurred_at DESC, id DESC LIMIT ? OFFSET ?")) {
                bind(select, args);
                select.setInt(args.size() + 1, safeSize);
                select.setLong(args.size() + 2, (long) safePage * safeSize);
                try (ResultSet rows = select.executeQuery()) {
                    while (rows.next()) {
                        items.add(new Row(rows.getLong(1), rows.getTimestamp(2).toInstant(), rows.getString(3),
                                rows.getString(4), rows.getString(5), rows.getString(6), rows.getString(7),
                                rows.getString(8), rows.getString(9)));
                    }
                }
            }
            return new PageResponse<>(items, safePage, safeSize, total);
        } catch (SQLException exception) {
            throw new DependencyUnavailableException("AUDIT_LOG_UNAVAILABLE", "The audit log is not available");
        }
    }

    private static void bind(PreparedStatement statement, List<Object> args) throws SQLException {
        for (int i = 0; i < args.size(); i++) {
            statement.setObject(i + 1, args.get(i));
        }
    }
}
