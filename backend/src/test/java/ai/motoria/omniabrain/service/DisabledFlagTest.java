package ai.motoria.omniabrain.service;

import ai.motoria.common.port.OmniaBrainEventsPort;
import ai.motoria.coverage.domain.ClaimComponent;
import ai.motoria.coverage.domain.ClaimStatus;
import ai.motoria.coverage.integration.ManualOperationsDesk;
import ai.motoria.coverage.integration.OmniaBrainOperationsDesk;
import ai.motoria.coverage.integration.OperationsDeskPort;
import ai.motoria.coverage.integration.OperationsDeskRouter;
import ai.motoria.omniabrain.TestFields;
import ai.motoria.payment.integration.OmniaBrainPaymentGateway;
import ai.motoria.payment.integration.PaymentGateway;
import ai.motoria.payment.service.PaymentGateways;
import ai.motoria.payment.service.PaymentSettings;
import io.quarkus.runtime.LaunchMode;
import jakarta.enterprise.inject.Instance;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-integracion-omniabrain: with motoria.omniabrain.enabled=false the rest of Motoria behaves as before. */
class DisabledFlagTest {

    @Test
    void claimsStayOnTheManualDeskWhileDisabled() {
        OmniaBrainEventsPort port = mock(OmniaBrainEventsPort.class);
        ManualOperationsDesk manual = mock(ManualOperationsDesk.class);
        OmniaBrainOperationsDesk omnia = mock(OmniaBrainOperationsDesk.class);
        OperationsDeskRouter router = new OperationsDeskRouter();
        TestFields.set(router, "omniaBrain", port);
        TestFields.set(router, "manual", manual);
        TestFields.set(router, "omniaBrainDesk", omnia);
        OperationsDeskPort.ClaimTicket ticket = new OperationsDeskPort.ClaimTicket(UUID.randomUUID(), "MOT-A-1", "C-1",
                ClaimComponent.values()[0], ClaimStatus.REPORTED, false);

        when(port.enabled()).thenReturn(false);
        router.claimOpened(ticket);
        verify(manual).claimOpened(ticket);
        verify(omnia, never()).claimOpened(any());

        when(port.enabled()).thenReturn(true);
        router.claimUpdated(ticket);
        verify(omnia).claimUpdated(ticket);
    }

    @Test
    @SuppressWarnings("unchecked")
    void theOmniaBrainPaymentProviderNeedsTheIntegrationEnabled() {
        OmniaBrainPaymentGateway gateway = mock(OmniaBrainPaymentGateway.class);
        when(gateway.name()).thenReturn("omniabrain");
        Instance<PaymentGateway> instance = mock(Instance.class);
        when(instance.iterator()).thenAnswer(invocation -> List.<PaymentGateway>of(gateway).iterator());
        PaymentSettings settings = new PaymentSettings();
        TestFields.set(settings, "provider", "omniabrain");
        PaymentGateways gateways = new PaymentGateways();
        TestFields.set(gateways, "gateways", instance);
        TestFields.set(gateways, "settings", settings);

        when(gateway.enabled()).thenReturn(false);
        assertThrows(IllegalStateException.class, () -> invokeValidate(gateways));
        when(gateway.enabled()).thenReturn(true);
        assertDoesNotThrow(() -> invokeValidate(gateways));
        // the default provider keeps working without the integration
        TestFields.set(settings, "provider", "none");
        when(gateway.enabled()).thenReturn(false);
        assertDoesNotThrow(() -> invokeValidate(gateways));
    }

    private static void invokeValidate(PaymentGateways gateways) throws Exception {
        var method = PaymentGateways.class.getDeclaredMethod("validate", LaunchMode.class, List.class);
        method.setAccessible(true);
        try {
            method.invoke(gateways, LaunchMode.NORMAL, List.of("prod"));
        } catch (java.lang.reflect.InvocationTargetException exception) {
            if (exception.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw exception;
        }
    }
}
