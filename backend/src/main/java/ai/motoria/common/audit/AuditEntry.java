package ai.motoria.common.audit;

import java.time.Instant;

/** One row of audit.audit_log (append only). No personal data: ids and codes only. */
public record AuditEntry(
        Instant occurredAt,
        String actor,
        String roles,
        String action,
        String resource,
        String clientIp,
        String outcome,
        String errorCode) {

    static final String OK = "OK";
    static final String FAIL = "FAIL";
    /** Error code of an action that returned normally but whose transaction did not commit. */
    static final String ROLLBACK = "ROLLBACK";

    /** The same entry for a transaction that rolled back: never OK; keeps the error code of the action if any. */
    AuditEntry rolledBack() {
        return new AuditEntry(occurredAt, actor, roles, action, resource, clientIp, FAIL,
                errorCode == null ? ROLLBACK : errorCode);
    }
}
