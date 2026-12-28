package ai.motoria.vehicle.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-cobros-motoria: the operator only sees (and buys the report of) paid requests. */
class RegistryRequestPaymentTest {

    private final UUID charge = UUID.randomUUID();

    private RegistryRequest awaiting() {
        RegistryRequest request = RegistryRequest.openAwaitingPayment(UUID.randomUUID(), UUID.randomUUID(),
                new BigDecimal("5000"), "CRC");
        request.attachCharge(charge);
        return request;
    }

    @Test
    void anUnpaidRequestCannotBeFulfilled() {
        RegistryRequest request = awaiting();

        assertEquals(RegistryRequestStatus.AWAITING_PAYMENT, request.getStatus());
        assertThrows(IllegalStateException.class, () -> request.fulfill(UUID.randomUUID(), "op", java.time.Instant.now()));
    }

    @Test
    void thePaymentOfItsChargeQueuesTheRequest() {
        RegistryRequest request = awaiting();

        assertFalse(request.markPaid(UUID.randomUUID()));
        assertTrue(request.markPaid(charge));
        assertEquals(RegistryRequestStatus.PENDING, request.getStatus());
    }

    @Test
    void anUnpaidChargeCancelsTheRequest() {
        RegistryRequest request = awaiting();

        request.cancelUnpaid(charge);

        assertEquals(RegistryRequestStatus.CANCELLED, request.getStatus());
        assertFalse(request.markPaid(charge));
    }
}
