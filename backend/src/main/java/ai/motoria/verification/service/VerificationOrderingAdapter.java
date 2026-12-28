package ai.motoria.verification.service;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.VerificationOrderingPort;
import ai.motoria.verification.domain.VerificationLevel;
import ai.motoria.verification.domain.VerificationStatus;
import ai.motoria.verification.dto.VerificationRequests;
import ai.motoria.verification.dto.VerificationViews;
import ai.motoria.verification.exception.VerificationErrorCodes;
import ai.motoria.verification.repository.VerificationOrderRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Implementation of {@link VerificationOrderingPort} (add-whatsapp-asistente): the order is created by
 * {@link VerificationOrderService#create} itself, so the WhatsApp channel follows exactly the portal rules.
 */
@ApplicationScoped
public class VerificationOrderingAdapter implements VerificationOrderingPort {

    @Inject
    VerificationOrderService service;

    @Inject
    VerificationSettings settings;

    @Inject
    VerificationOrderRepository repository;

    @Inject
    ChargePort chargePort;

    @Override
    @Transactional
    public boolean paidFor(UUID requesterId, String plate) {
        if (requesterId == null || plate == null) {
            return false;
        }
        String key = plate.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        return !key.isEmpty() && repository.paidByPlate(requesterId, key);
    }

    @Override
    public Optional<Price> price(String level) {
        VerificationLevel parsed = level(level);
        if (parsed == null || !chargePort.available()) {
            return Optional.empty();
        }
        return settings.price(parsed).map(amount -> new Price(amount, settings.currency()));
    }

    /**
     * In its own transaction: a refused order (price, limit, payment provider) must not roll back the conversation that
     * asked for it.
     */
    @Override
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public PlacedOrder place(UUID requesterId, String plate, String level, String contactName, String contactPhone,
                             boolean ownerConsent) {
        VerificationLevel parsed = level(level);
        if (parsed == null) {
            throw new InvalidRequestException(VerificationErrorCodes.VERIFICATION_NOT_AVAILABLE, "Unknown level");
        }
        BigDecimal accepted = settings.price(parsed).orElse(null);
        VerificationViews.Order order = service.create(requesterId, new VerificationRequests.CreateOrder(plate, null,
                parsed, accepted, contactName, contactPhone, null, ownerConsent));
        return new PlacedOrder(order.id(), order.code(), order.plate(), order.level().name(), order.amount(),
                order.currency(), order.checkoutUrl());
    }

    @Override
    @Transactional
    public Optional<OrderStatus> findByCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        return repository.findByCode(code.strip().toUpperCase(Locale.ROOT)).map(order -> {
            String checkout = order.getStatus() == VerificationStatus.PENDING_PAYMENT && order.getChargeId() != null
                    ? chargePort.find(order.getChargeId()).map(ChargeSnapshot::checkoutUrl).orElse(null) : null;
            return new OrderStatus(order.getId(), order.getCode(), order.getPlate(), order.getLevel().name(),
                    order.getStatus().name(), order.getRequesterId(), order.getContactPhone(), checkout,
                    order.getUpdatedAt());
        });
    }

    private static VerificationLevel level(String level) {
        if (level == null) {
            return null;
        }
        try {
            return VerificationLevel.valueOf(level.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
