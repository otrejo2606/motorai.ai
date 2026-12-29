package ai.motoria.payment.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ai.motoria.common.domain.ChargePurpose;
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

    // ---------- notifications of a provider that is not the active one (audit #11) ----------

    @SuppressWarnings("unchecked")
    private PaymentGateway[] sandboxActiveWith(PaymentGateway other) {
        PaymentGateway sandbox = mock(PaymentGateway.class);
        when(sandbox.name()).thenReturn("sandbox");
        when(sandbox.simulated()).thenReturn(true);
        Instance<PaymentGateway> all = mock(Instance.class);
        when(all.iterator()).thenAnswer(invocation -> List.of(sandbox, other).iterator());
        gateways.gateways = all;
        return new PaymentGateway[] {sandbox, other};
    }

    @Test
    void aConfiguredRealProviderTakesItsNotificationsWhenItIsNotTheActiveOne() {
        PaymentGateway cybersource = mock(PaymentGateway.class);
        when(cybersource.name()).thenReturn("cybersource");
        sandboxActiveWith(cybersource);
        when(gateways.settings.provider()).thenReturn("none");

        assertEquals(java.util.Optional.of(cybersource), gateways.forNotifications("cybersource"));
        assertEquals(java.util.Optional.of(cybersource), gateways.forNotifications("CyberSource"));
        assertEquals(java.util.Optional.empty(), gateways.forNotifications("acme"));
    }

    @Test
    void aProviderWithoutItsConfigurationNeverVerifiesANotification() {
        PaymentGateway cybersource = mock(PaymentGateway.class);
        when(cybersource.name()).thenReturn("cybersource");
        org.mockito.Mockito.doThrow(new IllegalStateException("not configured")).when(cybersource).checkConfiguration();
        sandboxActiveWith(cybersource);

        assertEquals(java.util.Optional.empty(), gateways.forNotifications("cybersource"));
    }

    @Test
    void aSimulatorOnlyTakesNotificationsWhileItIsTheActiveProvider() {
        PaymentGateway cybersource = mock(PaymentGateway.class);
        when(cybersource.name()).thenReturn("cybersource");
        PaymentGateway sandbox = sandboxActiveWith(cybersource)[0];

        assertEquals(java.util.Optional.of(sandbox), gateways.forNotifications("sandbox"));

        when(gateways.settings.provider()).thenReturn("cybersource");
        assertEquals(java.util.Optional.empty(), gateways.forNotifications("sandbox"));
        assertEquals(java.util.Optional.of(cybersource), gateways.forNotifications("cybersource"));
    }

    // ---------- a provider with purposes of its own (add-pagos-facturero) ----------

    @Test
    void aPurposeWithItsOwnProviderDoesNotUseTheActiveOne() {
        PaymentGateway facturero = mock(PaymentGateway.class);
        when(facturero.name()).thenReturn("facturero");
        when(facturero.takes(ChargePurpose.PROMOTION)).thenReturn(true);
        PaymentGateway sandbox = sandboxActiveWith(facturero)[0];

        assertEquals(java.util.Optional.of(facturero), gateways.forPurpose(ChargePurpose.PROMOTION));
        assertEquals(java.util.Optional.of(sandbox), gateways.forPurpose(ChargePurpose.PARTS_ORDER));
        when(gateways.settings.provider()).thenReturn("none");
        assertEquals(java.util.Optional.of(facturero), gateways.forPurpose(ChargePurpose.PROMOTION));
        assertEquals(java.util.Optional.empty(), gateways.forPurpose(ChargePurpose.PARTS_ORDER));
    }

    @Test
    void aDedicatedProviderIsCheckedAtStartupAndIsNeverTheGeneralOne() {
        PaymentGateway facturero = mock(PaymentGateway.class);
        when(facturero.name()).thenReturn("facturero");
        sandboxActiveWith(facturero);
        when(gateways.settings.provider()).thenReturn("facturero");
        assertThrows(IllegalStateException.class, () -> gateways.validate(LaunchMode.NORMAL, List.of("prod")));

        when(gateways.settings.provider()).thenReturn("none");
        assertDoesNotThrow(() -> gateways.validate(LaunchMode.NORMAL, List.of("prod")));
        when(facturero.dedicated()).thenReturn(true);
        org.mockito.Mockito.doThrow(new IllegalStateException("not configured")).when(facturero).checkConfiguration();
        assertThrows(IllegalStateException.class, () -> gateways.validate(LaunchMode.NORMAL, List.of("prod")));
    }
}
