package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.CarService;
import ai.motoria.carservice.domain.CarServiceTestData;
import ai.motoria.carservice.domain.ServiceBooking;
import ai.motoria.carservice.domain.VehicleSize;
import ai.motoria.carservice.dto.ServiceRequests;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.exception.CarServiceErrorCodes;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.PartsForServicesPort;
import ai.motoria.common.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-servicios-carro: a mixed pack is bought complete in one charge, with the appointment of every service chosen in
 * the same step; no slot, no charge. A product with its installation is one charge too.
 */
class PurchaseServiceTest {

    private final CarServiceFixture fixture = new CarServiceFixture();
    private final PurchaseService purchases = new PurchaseService();
    private final UUID tintPartner = UUID.randomUUID();
    private final UUID ppfPartner = UUID.randomUUID();
    private final Instant first = CarServiceFixture.NOW.plus(Duration.ofDays(3));
    private final Instant second = CarServiceFixture.NOW.plus(Duration.ofDays(4));
    private CarService tint;
    private CarService ppf;
    private PartsForServicesPort.Pack pack;
    private final PartsForServicesPort.Product mats = new PartsForServicesPort.Product(UUID.randomUUID(),
            UUID.randomUUID(), "Tienda", "Alfombras", "interior", new BigDecimal("89000"), 4, true, false, null, true,
            true);

    @BeforeEach
    void setUp() {
        purchases.bookingService = fixture.bookings;
        purchases.parts = mock(PartsForServicesPort.class);
        purchases.vehicles = fixture.bookings.vehicles;
        purchases.currentUser = mock(CurrentUser.class);
        when(purchases.currentUser.id()).thenReturn(fixture.customer);
        fixture.vehicle(VehicleSize.SUV);
        tint = CarService.create(tintPartner, CarServiceTestData.data(
                ai.motoria.carservice.domain.ServiceCategory.TINT_PPF,
                CarServiceTestData.prices(95000, 110000, 130000, 150000, 165000)));
        ppf = CarService.create(ppfPartner, CarServiceTestData.data(
                ai.motoria.carservice.domain.ServiceCategory.TINT_PPF,
                CarServiceTestData.prices(380000, 420000, 480000, 520000, 560000)));
        when(fixture.bookings.services.findById(tint.getId())).thenReturn(tint);
        when(fixture.bookings.services.findById(ppf.getId())).thenReturn(ppf);
        pack = new PartsForServicesPort.Pack(UUID.randomUUID(), "Pack Carro Nuevo", null, new BigDecimal("10"), true,
                List.of(), List.of(new PartsForServicesPort.PackProduct(mats, 1)), List.of(tint.getId(), ppf.getId()),
                1);
        when(purchases.parts.pack(pack.id())).thenReturn(Optional.of(pack));
        when(purchases.parts.place(any(), eq(fixture.customer), anyList(), any(), any())).thenReturn(
                new PartsForServicesPort.Placement(List.of(UUID.randomUUID()), new BigDecimal("80100"),
                        new BigDecimal("8900")));
    }

    @Test
    void theWholePackIsOneChargeWithTheDiscountOnServicesAndProducts() {
        ServiceViews.Purchase purchase = purchases.purchase(new ServiceRequests.Purchase(pack.id(), null, null,
                List.of(slot(tint, first), slot(ppf, second)), null, null));

        // Services: (130 000 + 480 000) - 10 % = 549 000; products as the parts module priced them: 80 100.
        assertEquals(CarServiceFixture.crc(549000), purchase.servicesTotal());
        assertEquals(new BigDecimal("80100"), purchase.productsTotal());
        ArgumentCaptor<ChargeRequest> charge = ArgumentCaptor.forClass(ChargeRequest.class);
        verify(fixture.bookings.chargePort, times(1)).open(charge.capture());
        assertEquals(0, new BigDecimal("629100").compareTo(charge.getValue().amount()));
        assertEquals(purchase.purchaseId(), charge.getValue().referenceId());
        verify(purchases.parts).attachCharge(eq(purchase.purchaseId()), any());
        ArgumentCaptor<ServiceBooking> saved = ArgumentCaptor.forClass(ServiceBooking.class);
        verify(fixture.bookings.bookings, times(2)).persist(saved.capture());
        saved.getAllValues().forEach(booking -> {
            assertEquals("PACK", booking.getDiscountReason());
            assertEquals(purchase.purchaseId(), booking.getPurchaseId());
        });
    }

    @Test
    void aPackWithoutEveryServiceIsRefused() {
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> purchases.purchase(
                new ServiceRequests.Purchase(pack.id(), null, null, List.of(slot(tint, first)), null, null)));
        assertEquals(CarServiceErrorCodes.SERVICES_PACK_INCOMPLETE, error.getCode());
        verify(fixture.bookings.chargePort, never()).open(any());
        verify(fixture.bookings.agenda, never()).reserve(any(), any(), any());
    }

    @Test
    void ifOneSlotIsGoneNothingIsCharged() {
        org.mockito.Mockito.doThrow(new InvalidStateException("PARTNER_SLOT_FULL", "full"))
                .when(fixture.bookings.agenda).reserve(eq(ppfPartner), any(), any());
        assertThrows(MotoriaException.class, () -> purchases.purchase(new ServiceRequests.Purchase(pack.id(), null,
                null, List.of(slot(tint, first), slot(ppf, second)), null, null)));
        verify(fixture.bookings.chargePort, never()).open(any());
        verify(purchases.parts, never()).place(any(), any(), anyList(), any(), any());
    }

    @Test
    void aProductOutOfStockStopsThePack() {
        PartsForServicesPort.Product gone = new PartsForServicesPort.Product(mats.offerId(), mats.storeId(),
                "Tienda", "Alfombras", "interior", new BigDecimal("89000"), 0, true, false, null, true, true);
        PartsForServicesPort.Pack empty = new PartsForServicesPort.Pack(pack.id(), pack.name(), null,
                pack.discountPct(), true, List.of(), List.of(new PartsForServicesPort.PackProduct(gone, 1)),
                pack.serviceIds(), 1);
        when(purchases.parts.pack(pack.id())).thenReturn(Optional.of(empty));
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> purchases.purchase(
                new ServiceRequests.Purchase(pack.id(), null, null, List.of(slot(tint, first), slot(ppf, second)),
                        null, null)));
        assertEquals(CarServiceErrorCodes.SERVICES_PACK_UNAVAILABLE, error.getCode());
        verify(fixture.bookings.chargePort, never()).open(any());
    }

    @Test
    void aProductIsInstalledOnlyByAWorkshopThatInstallsItsCategory() {
        CarService installation = CarServiceTestData.installation(UUID.randomUUID());
        when(fixture.bookings.services.findById(installation.getId())).thenReturn(installation);
        PartsForServicesPort.Product snorkel = new PartsForServicesPort.Product(UUID.randomUUID(), UUID.randomUUID(),
                "Tienda", "Snorkel", "off-road", new BigDecimal("189000"), 4, true, true, null, true, true);
        when(purchases.parts.product(snorkel.offerId())).thenReturn(Optional.of(snorkel));
        when(purchases.parts.product(mats.offerId())).thenReturn(Optional.of(mats));

        ServiceViews.Purchase purchase = purchases.purchase(new ServiceRequests.Purchase(null, snorkel.offerId(), 1,
                List.of(slot(installation, first)), null, null));
        assertEquals(CarServiceFixture.crc(55000), purchase.servicesTotal());

        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> purchases.purchase(
                new ServiceRequests.Purchase(null, mats.offerId(), 1, List.of(slot(installation, first)), null,
                        null)));
        assertEquals(CarServiceErrorCodes.SERVICES_INSTALL_NOT_OFFERED, error.getCode());
    }

    private static ServiceRequests.ServiceSlot slot(CarService service, Instant startsAt) {
        return new ServiceRequests.ServiceSlot(service.getId(), startsAt, false, null);
    }
}
