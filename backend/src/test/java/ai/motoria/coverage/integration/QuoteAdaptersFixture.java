package ai.motoria.coverage.integration;

import ai.motoria.common.port.OmniaBrainEventsPort;
import ai.motoria.coverage.service.CoverageSettings;

/** Builds the quote adapters for unit tests of other packages. */
public final class QuoteAdaptersFixture {

    private QuoteAdaptersFixture() {
    }

    public static InsuranceQuoteAdapters adapters(CoverageSettings settings, OmniaBrainEventsPort omniaBrain) {
        InsuranceQuoteAdapters adapters = new InsuranceQuoteAdapters();
        adapters.settings = settings;
        SimulatorInsuranceQuoteAdapter simulator = new SimulatorInsuranceQuoteAdapter();
        simulator.settings = settings;
        adapters.simulator = simulator;
        BrokerNexusInsuranceQuoteAdapter brokerNexus = new BrokerNexusInsuranceQuoteAdapter();
        brokerNexus.settings = settings;
        brokerNexus.omniaBrain = omniaBrain;
        adapters.brokerNexus = brokerNexus;
        adapters.manual = new ManualInsuranceQuoteAdapter();
        return adapters;
    }
}
