package ai.motoria.coverage.integration;

import ai.motoria.common.port.OmniaBrainEventsPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * The claims desk in use: OmniaBrain when the integration is enabled ({@code motoria.omniabrain.enabled}), otherwise the
 * manual desk of the pilot (unchanged behavior).
 */
@ApplicationScoped
public class OperationsDeskRouter implements OperationsDeskPort {

    @Inject
    OmniaBrainEventsPort omniaBrain;

    @Inject
    ManualOperationsDesk manual;

    @Inject
    OmniaBrainOperationsDesk omniaBrainDesk;

    @Override
    public void claimOpened(ClaimTicket ticket) {
        desk().claimOpened(ticket);
    }

    @Override
    public void claimUpdated(ClaimTicket ticket) {
        desk().claimUpdated(ticket);
    }

    OperationsDeskPort desk() {
        return omniaBrain.enabled() ? omniaBrainDesk : manual;
    }
}
