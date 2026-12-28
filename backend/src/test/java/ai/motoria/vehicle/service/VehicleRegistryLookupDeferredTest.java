package ai.motoria.vehicle.service;

import ai.motoria.common.port.VehicleRegistryPort.RegistryCheckAnswer;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.vehicle.domain.RegistryLookupPurpose;
import ai.motoria.vehicle.domain.RegistryLookupStatus;
import ai.motoria.vehicle.dto.RegistryLookupResponse;
import ai.motoria.vehicle.integration.VehicleRegistryLookupPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-publicacion-pagada: with a publication fee the seller lookup never pays a registry query before the payment;
 * fresh data is still shown because it costs nothing.
 */
class VehicleRegistryLookupDeferredTest {

    private final UUID vehicleId = UUID.randomUUID();
    private final UUID sellerId = UUID.randomUUID();
    private VehicleRegistryLookupService service;
    private VehicleRegistryLookupPort registryLookupPort;

    @BeforeEach
    void setUp() {
        service = new VehicleRegistryLookupService();
        service.applier = mock(VehicleRegistryLookupApplier.class);
        registryLookupPort = mock(VehicleRegistryLookupPort.class);
        service.registryLookupPort = registryLookupPort;
        service.vehicleService = mock(VehicleService.class);
        service.currentUser = mock(CurrentUser.class);
        service.settings = new VehicleRegistrySettings();
        service.settings.publicationFee = Optional.of(BigDecimal.valueOf(5000));
        when(service.currentUser.id()).thenReturn(sellerId);
        when(registryLookupPort.providerName()).thenReturn("credid");
    }

    @Test
    void sellerLookupIsDeferredUntilThePayment() {
        when(service.applier.prepare(eq(vehicleId), eq(sellerId), eq(RegistryLookupPurpose.SELLER_LOOKUP), anyBoolean(),
                anyString())).thenReturn(new VehicleRegistryLookupApplier.Prepared("BXY123", null));

        RegistryLookupResponse response = service.lookup(vehicleId);

        assertEquals(RegistryLookupStatus.DEFERRED, response.registryLookupStatus());
        verify(registryLookupPort, never()).lookup(any());
    }

    @Test
    void freshDataIsStillShownBeforeThePayment() {
        when(service.applier.prepare(eq(vehicleId), eq(sellerId), eq(RegistryLookupPurpose.SELLER_LOOKUP), anyBoolean(),
                anyString())).thenReturn(new VehicleRegistryLookupApplier.Prepared(null,
                RegistryLookupResult.of(RegistryLookupStatus.REUSED)));

        assertEquals(RegistryLookupStatus.REUSED, service.lookup(vehicleId).registryLookupStatus());
        verify(registryLookupPort, never()).lookup(any());
    }

    @Test
    void registryDownAfterThePaymentIsRetried() {
        when(service.applier.prepare(eq(vehicleId), eq(sellerId), eq(RegistryLookupPurpose.LISTING_PAID), anyBoolean(),
                anyString())).thenReturn(new VehicleRegistryLookupApplier.Prepared(null,
                RegistryLookupResult.failed(RegistryLookupStatus.QUOTA_EXHAUSTED, "VEHICLE_REGISTRY_QUOTA_EXHAUSTED")));

        assertEquals(RegistryCheckAnswer.RETRY, service.checkForPaidListing(vehicleId, sellerId));
    }
}
