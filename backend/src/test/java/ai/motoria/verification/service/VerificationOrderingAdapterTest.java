package ai.motoria.verification.service;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.VerificationOrderingPort;
import ai.motoria.verification.domain.VerificationLevel;
import ai.motoria.verification.domain.VerificationStatus;
import ai.motoria.verification.dto.VerificationRequests;
import ai.motoria.verification.dto.VerificationViews;
import ai.motoria.verification.repository.VerificationOrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-whatsapp-asistente D6: the WhatsApp channel places orders through the same service and price as the portal. */
class VerificationOrderingAdapterTest {

    private final VerificationOrderService service = mock(VerificationOrderService.class);
    private final ChargePort chargePort = mock(ChargePort.class);
    private VerificationOrderingAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new VerificationOrderingAdapter();
        adapter.service = service;
        adapter.chargePort = chargePort;
        adapter.repository = mock(VerificationOrderRepository.class);
        VerificationSettings settings = new VerificationSettings();
        settings.basicPrice = Optional.of(new BigDecimal("29"));
        settings.fullPrice = Optional.empty();
        settings.currency = "USD";
        settings.country = "CR";
        settings.consentVersion = "2026-12";
        settings.reportLinkValidity = Duration.ofDays(30);
        settings.maxPendingPerUser = 3;
        adapter.settings = settings;
        when(chargePort.available()).thenReturn(true);
    }

    @Test
    void pricesComeFromTheConfigurationAndNeedPayments() {
        assertEquals(new BigDecimal("29"), adapter.price("basic").orElseThrow().amount());
        assertTrue(adapter.price("FULL").isEmpty());
        assertTrue(adapter.price("other").isEmpty());
        when(chargePort.available()).thenReturn(false);
        assertTrue(adapter.price("BASIC").isEmpty());
    }

    @Test
    void placesTheOrderWithTheConfiguredPrice() {
        UUID requester = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        when(service.create(eq(requester), any())).thenReturn(new VerificationViews.Order(orderId, "VER-ABCDE", "BCD123",
                null, VerificationLevel.BASIC, new BigDecimal("29"), "USD", VerificationStatus.PENDING_PAYMENT,
                UUID.randomUUID(), "https://pay.example/1", Instant.now(), null, null, null, null, false, null));

        VerificationOrderingPort.PlacedOrder order = adapter.place(requester, "BCD123", "BASIC", "Ana Mora",
                "+50688887777", false);

        ArgumentCaptor<VerificationRequests.CreateOrder> request = ArgumentCaptor.forClass(VerificationRequests.CreateOrder.class);
        verify(service).create(eq(requester), request.capture());
        assertEquals(new BigDecimal("29"), request.getValue().acceptedPrice());
        assertEquals(VerificationLevel.BASIC, request.getValue().level());
        assertEquals("+50688887777", request.getValue().contactPhone());
        assertEquals("VER-ABCDE", order.code());
        assertEquals("https://pay.example/1", order.checkoutUrl());
        assertThrows(InvalidRequestException.class, () -> adapter.place(requester, "BCD123", "GOLD", "Ana", "+506", false));
    }
}
