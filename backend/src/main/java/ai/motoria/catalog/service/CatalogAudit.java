package ai.motoria.catalog.service;

import ai.motoria.common.persistence.AuditSubject;
import io.quarkus.logging.Log;

/**
 * Audit trail of the writes of the ADMIN on the catalog (OWASP A09, ISO/IEC 27001 A.8.15): one structured line per
 * action with the subject of the token (never a name, email nor any other personal data) and the code it touched. The
 * rows keep only the last change (created_by, updated_by, decided_by); this line keeps every one of them.
 */
final class CatalogAudit {

    private CatalogAudit() {
    }

    static void write(String action, Object target) {
        Log.infov("catalog.audit action={0} target={1} actor={2}", action, target, AuditSubject.current());
    }
}
