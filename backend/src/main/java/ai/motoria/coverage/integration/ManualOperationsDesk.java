package ai.motoria.coverage.integration;

import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;

/**
 * Manual desk of the pilot (design D10): nothing is sent; the case appears in the backoffice claims tray and the
 * operator works it there. Replaced by the OmniaBrain adapter once its documentation exists (task 1.8).
 */
@ApplicationScoped
@Typed(ManualOperationsDesk.class)
public class ManualOperationsDesk implements OperationsDeskPort {

    @Override
    public void claimOpened(ClaimTicket ticket) {
        Log.infov("coverage.claim.desk.manual opened code={0} component={1}", ticket.code(), ticket.component());
    }

    @Override
    public void claimUpdated(ClaimTicket ticket) {
        Log.infov("coverage.claim.desk.manual updated code={0} status={1}", ticket.code(), ticket.status());
    }
}
