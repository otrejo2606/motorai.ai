package ai.motoria.parts.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.PaidServicePort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.UUID;

/**
 * add-marketplace-accesorios: the payment module tells the marketplace when the charge of an order is paid (the store
 * gets it) or closed without payment (the products go back to stock). Returning false refunds the charge.
 */
@ApplicationScoped
public class PartsOrderPayments implements PaidServicePort {

    @Inject
    OrderService orderService;

    @Override
    public ChargePurpose purpose() {
        return ChargePurpose.PARTS_ORDER;
    }

    @Override
    public boolean onPaid(UUID referenceId, UUID chargeId) {
        return orderService.paid(referenceId, chargeId);
    }

    @Override
    public void onUnpaid(UUID referenceId, UUID chargeId) {
        orderService.unpaid(referenceId, chargeId);
    }
}
