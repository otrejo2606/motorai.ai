package ai.motoria.coverage.integration;

import ai.motoria.coverage.domain.InsuranceQuoteAdapterKind;
import ai.motoria.coverage.service.CoverageSettings;
import io.quarkus.logging.Log;
import io.quarkus.runtime.LaunchMode;
import io.quarkus.runtime.StartupEvent;
import io.quarkus.runtime.configuration.ConfigUtils;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

import java.util.List;
import java.util.Optional;

/**
 * The quote adapter chosen by {@code motoria.coverage.insurance-quote.adapter} (design D14): {@code simulator},
 * {@code brokernexus}, {@code manual} or {@code off}. At startup it refuses the simulator in production unless the
 * explicit "demo" profile is active (its insurers and prices are fictitious).
 */
@ApplicationScoped
public class InsuranceQuoteAdapters {

    static final String DEMO_PROFILE = "demo";

    @Inject
    CoverageSettings settings;

    @Inject
    SimulatorInsuranceQuoteAdapter simulator;

    @Inject
    BrokerNexusInsuranceQuoteAdapter brokerNexus;

    @Inject
    ManualInsuranceQuoteAdapter manual;

    void check(@Observes StartupEvent event) {
        validate(LaunchMode.current(), ConfigUtils.getProfiles());
    }

    void validate(LaunchMode mode, List<String> profiles) {
        Optional<InsuranceQuoteAdapterKind> kind = InsuranceQuoteAdapterKind.parse(settings.quoteAdapter());
        if (kind.isEmpty()) {
            Log.infov("coverage.insurance-quote adapter={0}: the online quote is off, only the contact is offered",
                    settings.quoteAdapter());
            return;
        }
        if (kind.get() == InsuranceQuoteAdapterKind.SIMULATOR && mode == LaunchMode.NORMAL) {
            if (!profiles.contains(DEMO_PROFILE)) {
                throw new IllegalStateException("The insurance quote simulator is not allowed in production");
            }
            Log.warn("Insurance quote simulator enabled by the demo profile: insurers and premiums are fictitious.");
        }
    }

    /** The configured adapter, or empty when the quoter is off. */
    public Optional<InsuranceQuotePort> configured() {
        return InsuranceQuoteAdapterKind.parse(settings.quoteAdapter()).map(this::of);
    }

    /** The configured adapter when it can quote now. */
    public Optional<InsuranceQuotePort> active() {
        return configured().filter(InsuranceQuotePort::available);
    }

    InsuranceQuotePort of(InsuranceQuoteAdapterKind kind) {
        return switch (kind) {
            case SIMULATOR -> simulator;
            case BROKERNEXUS -> brokerNexus;
            case MANUAL -> manual;
        };
    }
}
