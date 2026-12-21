package ai.motoria.coverage.integration;

import ai.motoria.common.port.OmniaBrainEventsPort;
import ai.motoria.coverage.domain.InsuranceQuoteAdapterKind;
import ai.motoria.coverage.service.CoverageSettingsFixture;
import io.quarkus.runtime.LaunchMode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** add-respaldo-aliados D14: the adapter is chosen by configuration; the simulator never runs in production. */
class InsuranceQuoteAdaptersTest {

    @Test
    void theSimulatorIsRefusedInProductionWithoutTheDemoProfile() {
        InsuranceQuoteAdapters adapters = QuoteAdaptersFixture.adapters(CoverageSettingsFixture.quotes("simulator"),
                mock(OmniaBrainEventsPort.class));
        assertThrows(IllegalStateException.class, () -> adapters.validate(LaunchMode.NORMAL, List.of("prod")));
        assertDoesNotThrow(() -> adapters.validate(LaunchMode.NORMAL, List.of("prod", "demo")));
        assertDoesNotThrow(() -> adapters.validate(LaunchMode.TEST, List.of("test")));
    }

    @Test
    void offLeavesOnlyTheContact() {
        InsuranceQuoteAdapters adapters = QuoteAdaptersFixture.adapters(CoverageSettingsFixture.quotes("off"),
                mock(OmniaBrainEventsPort.class));
        assertTrue(adapters.active().isEmpty());
        assertDoesNotThrow(() -> adapters.validate(LaunchMode.NORMAL, List.of("prod")));
    }

    @Test
    void brokerNexusNeedsTheOmniaBrainIntegration() {
        OmniaBrainEventsPort omniaBrain = mock(OmniaBrainEventsPort.class);
        InsuranceQuoteAdapters adapters = QuoteAdaptersFixture.adapters(CoverageSettingsFixture.quotes("brokernexus"),
                omniaBrain);
        assertTrue(adapters.active().isEmpty());
        when(omniaBrain.enabled()).thenReturn(true);
        assertEquals(InsuranceQuoteAdapterKind.BROKERNEXUS, adapters.active().orElseThrow().kind());
    }

    @Test
    void manualIsAlwaysAvailable() {
        InsuranceQuoteAdapters adapters = QuoteAdaptersFixture.adapters(CoverageSettingsFixture.quotes("manual"),
                mock(OmniaBrainEventsPort.class));
        assertEquals(InsuranceQuoteAdapterKind.MANUAL, adapters.active().orElseThrow().kind());
    }
}
