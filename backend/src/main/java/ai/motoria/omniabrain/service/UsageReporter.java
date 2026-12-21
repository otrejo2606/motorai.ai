package ai.motoria.omniabrain.service;

import ai.motoria.common.port.OmniaBrainEventsPort;
import ai.motoria.common.signal.ChargePaidSignal;
import ai.motoria.omniabrain.repository.AgencyContractRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

/**
 * Billable usage of agencies (design D4): when an agency with a contract pays a featured placement or a verification,
 * the use is reported with the charge that already paid it, so OmniaBrain shows it in the monthly detail without
 * billing it twice. Runs in the payment's transaction.
 */
@ApplicationScoped
public class UsageReporter {

    @Inject
    OmniaBrainSettings settings;

    @Inject
    AgencyContractRepository contracts;

    @Inject
    OmniaBrainEventsPort events;

    void onPaid(@Observes ChargePaidSignal paid) {
        if (!settings.enabled()) {
            return;
        }
        String kind = switch (paid.purpose()) {
            case PROMOTION -> "FEATURED";
            case VERIFICATION_ORDER -> "VERIFICATION";
            case ASSISTED_SALE -> "ASSISTED_SALE";
            default -> null;
        };
        if (kind == null || contracts.findByIdOptional(paid.payerId()).isEmpty()) {
            return;
        }
        events.reportUsage(new OmniaBrainEventsPort.UsageReport(kind, paid.payerId(), paid.referenceId().toString(), 1,
                paid.amount(), paid.currency(), paid.chargeId(), paid.paidAt()));
    }

}
