package ai.motoria.highend.service;

import ai.motoria.common.port.ListingSegmentPort;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.highend.domain.AdvisorRequest;
import ai.motoria.highend.domain.AdvisorRequestKind;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * add-gama-alta-coleccion: a request to the advisor tells the configured advisors (without the buyer's message) and
 * acknowledges it to the buyer; invalid advisor ids are skipped.
 */
class HighEndNotifierTest {

    private final NotificationPort notifications = mock(NotificationPort.class);
    private final UUID listingId = UUID.randomUUID();
    private final UUID buyerId = UUID.randomUUID();

    private HighEndNotifier notifier(String... advisorIds) {
        HighEndNotifier notifier = new HighEndNotifier();
        notifier.notificationPort = notifications;
        notifier.advisorUserIds = Optional.of(List.of(advisorIds));
        return notifier;
    }

    private Optional<ListingSegmentPort.Facts> facts() {
        return Optional.of(new ListingSegmentPort.Facts(listingId, UUID.randomUUID(), "PUBLISHED", "CAR",
                "Mercedes-Benz 300 SL 1957", "Mercedes-Benz", "300 SL", null, null, null, new BigDecimal("1500000"),
                "USD", 1957, 40_000, "MOT-9001", "SAN_JOSE"));
    }

    @Test
    void anAdvisorRequestTellsTheAdvisorsAndAcknowledgesItToTheBuyer() {
        UUID advisor = UUID.randomUUID();
        AdvisorRequest request = AdvisorRequest.open(listingId, buyerId, AdvisorRequestKind.PRICE, "Mi teléfono es 8888-8888");

        notifier(advisor.toString(), "no-es-un-id").advisorRequested(request, facts());

        verify(notifications).notify(eq(advisor), eq(NotificationType.HIGH_END_ADVISOR_REQUEST),
                eq("Solicitud de precio: «Mercedes-Benz 300 SL 1957»"),
                argThat(body -> body.contains("MOT-9001") && !body.contains("8888")), isNull());
        verify(notifications).notify(eq(buyerId), eq(NotificationType.HIGH_END_ADVISOR_REQUEST),
                eq("Recibimos su solicitud"), contains("Un asesor de Motoria le contactará"), eq("/listings/" + listingId));
        verify(notifications, times(2)).notify(any(), any(), anyString(), anyString(), any());
    }

    @Test
    void withoutConfiguredAdvisorsOnlyTheBuyerIsAcknowledged() {
        AdvisorRequest request = AdvisorRequest.open(listingId, buyerId, AdvisorRequestKind.ADVISOR, null);
        HighEndNotifier notifier = new HighEndNotifier();
        notifier.notificationPort = notifications;
        notifier.advisorUserIds = Optional.empty();

        notifier.advisorRequested(request, Optional.empty());

        verify(notifications, times(1)).notify(any(), any(), anyString(), anyString(), any());
        verify(notifications).notify(eq(buyerId), eq(NotificationType.HIGH_END_ADVISOR_REQUEST), anyString(),
                contains("su vehículo de colección"), anyString());
    }

    @Test
    void amountsUseTheCurrencySymbolAndSpaces() {
        assertEquals("US$1 000", HighEndNotifier.money(new BigDecimal("1000"), "USD"));
        assertEquals("₡500 000", HighEndNotifier.money(new BigDecimal("500000"), "CRC"));
    }
}
