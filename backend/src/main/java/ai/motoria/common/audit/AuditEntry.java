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
}
