package ai.motoria.catalog.service;

import ai.motoria.catalog.domain.CatalogChangeLog;
import ai.motoria.catalog.repository.CatalogChangeLogRepository;
import ai.motoria.common.persistence.AuditSubject;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;

/**
 * Audit trail of the writes of the ADMIN on the catalog (OWASP A09, ISO/IEC 27001 A.8.15): a row of
 * {@code catalog.change_log} in the same transaction as the change, and one structured log line, both with the subject
 * of the token (never a name, an email nor any other personal data) and the code touched. The rows of the catalog keep
 * only the last change (created_by, updated_by, decided_by); this trail keeps every one of them.
 */
@ApplicationScoped
public class CatalogAuditTrail {

    @Inject
    CatalogChangeLogRepository changeLogRepository;

    public void record(String action, Object target) {
        String actor = AuditSubject.current();
        String value = target == null ? null : String.valueOf(target);
        changeLogRepository.persist(CatalogChangeLog.of(action, value, actor, Instant.now()));
        Log.infov("catalog.audit action={0} target={1} actor={2}", action, value, actor);
    }
}
