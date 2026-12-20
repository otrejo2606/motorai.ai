package ai.motoria.coverage.integration;

import ai.motoria.common.port.OmniaBrainEventsPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;

/**
 * Claims desk on OmniaBrain (add-integracion-omniabrain D6, add-respaldo-aliados task 1.8): each case opens a ticket and
 * each change updates it, through the integration outbox in the same transaction as the change. The ticket's status
 * changes come back signed and are validated against the case's state machine.
 */
@ApplicationScoped
@Typed(OmniaBrainOperationsDesk.class)
public class OmniaBrainOperationsDesk implements OperationsDeskPort {

    @Inject
    OmniaBrainEventsPort omniaBrain;

    @Override
    public void claimOpened(ClaimTicket ticket) {
        omniaBrain.openTicket(data(ticket));
    }

    @Override
    public void claimUpdated(ClaimTicket ticket) {
        omniaBrain.updateTicket(data(ticket));
    }

    static OmniaBrainEventsPort.ClaimTicketData data(ClaimTicket ticket) {
        return new OmniaBrainEventsPort.ClaimTicketData(ticket.claimId(), ticket.code(), ticket.contractNumber(),
                ticket.component() == null ? null : ticket.component().name(),
                ticket.status() == null ? null : ticket.status().name(), ticket.preexisting());
    }
}
