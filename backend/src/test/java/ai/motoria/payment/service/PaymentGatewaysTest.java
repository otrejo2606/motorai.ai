package ai.motoria.payment.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ai.motoria.payment.integration.PaymentGateway;
import io.quarkus.runtime.LaunchMode;
import jakarta.enterprise.inject.Instance;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PaymentGatewaysTest {

    private final PaymentGateways gateways = new PaymentGateways();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        PaymentGateway sandbox = mock(PaymentGateway.class);
        when(sandbox.name()).thenReturn("sandbox");
        Instance<PaymentGateway> all = mock(Instance.class);
        when(all.iterator()).thenAnswer(invocation -> List.of(sandbox).iterator());
        gateways.gateways = all;
        gateways.settings = mock(PaymentSettings.class);
        when(gateways.settings.provider()).thenReturn("sandbox");
    }

    @Test
    void sandboxIsRefusedInProduction() {
        assertThrows(IllegalStateException.class, () -> gateways.validate(LaunchMode.NORMAL, List.of("prod")));
    }

    @Test
    void sandboxIsAllowedInDevAndInTheExplicitDemoProfile() {
        assertDoesNotThrow(() -> gateways.validate(LaunchMode.DEVELOPMENT, List.of("dev")));
        assertDoesNotThrow(() -> gateways.validate(LaunchMode.NORMAL, List.of("prod", "demo")));
    }

    @Test
    void unknownProviderIsRefusedEvenInTheDemo() {
        when(gateways.settings.provider()).thenReturn("acme");
        assertThrows(IllegalStateException.class, () -> gateways.validate(LaunchMode.NORMAL, List.of("prod", "demo")));
    }

    @Test
    void theActiveProviderChecksItsConfigurationAtStartup() {
        PaymentGateway cybersource = mock(PaymentGateway.class);
        when(cybersource.name()).thenReturn("cybersource");
        org.mockito.Mockito.doThrow(new IllegalStateException("not configured")).when(cybersource).checkConfiguration();
        @SuppressWarnings("unchecked")
        Instance<PaymentGateway> all = mock(Instance.class);
        when(all.iterator()).thenAnswer(invocation -> List.of(cybersource).iterator());
        gateways.gateways = all;
        when(gateways.settings.provider()).thenReturn("cybersource");
        assertThrows(IllegalStateException.class, () -> gateways.validate(LaunchMode.NORMAL, List.of("prod")));
    }
}
