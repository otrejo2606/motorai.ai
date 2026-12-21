package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code verification} (add-whatsapp-asistente, design D6): the WhatsApp assistant places a «Verificar
 * otro carro» order with the same rules as the portal (price from configuration, payment first, owner consent for the
 * in-person review) and reads the status of an order by its code. Errors are the verification module's own
 * {@code MotoriaException}s.
 */
public interface VerificationOrderingPort {

    /** Price of a level ("BASIC" or "FULL"); empty when that level is not offered now. */
    Optional<Price> price(String level);

    PlacedOrder place(UUID requesterId, String plate, String level, String contactName, String contactPhone,
                      boolean ownerConsent);

    Optional<OrderStatus> findByCode(String code);

    /**
     * Whether this person paid a verification (any level, not refunded) for the plate (add-plan-maestro-comercial D6):
     * the assisted sale discounts it from its commission. Dashes and spaces of the plate do not count.
     */
    default boolean paidFor(UUID requesterId, String plate) {
        return false;
    }

    record Price(BigDecimal amount, String currency) {
    }

    record PlacedOrder(UUID id, String code, String plate, String level, BigDecimal amount, String currency,
                       String checkoutUrl) {
    }

    /** @param checkoutUrl only while the order waits for its payment */
    record OrderStatus(UUID id, String code, String plate, String level, String status, UUID requesterId,
                       String contactPhone, String checkoutUrl, Instant updatedAt) {
    }
}
