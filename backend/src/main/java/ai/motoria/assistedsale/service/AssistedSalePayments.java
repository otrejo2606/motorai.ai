package ai.motoria.assistedsale.service;

import ai.motoria.assistedsale.repository.AssistedSaleRepository;
import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.PaidServicePort;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.UUID;

/**
 * Payment of the commission of a closed assisted sale (add-plan-maestro-comercial D6). The sale is already closed: a
 * paid charge only records it; an unpaid one lets the backoffice issue it again.
 */
@ApplicationScoped
public class AssistedSalePayments implements PaidServicePort {

    @Inject
    AssistedSaleRepository repository;

    @Override
    public ChargePurpose purpose() {
        return ChargePurpose.ASSISTED_SALE;
    }

    @Override
    public boolean onPaid(UUID referenceId, UUID chargeId) {
        return repository.findForUpdate(referenceId).map(sale -> {
            boolean paid = sale.chargePaid(chargeId, Instant.now());
            Log.infov("assisted_sale.commission.paid sale={0} applied={1}", referenceId, paid);
            return paid;
        }).orElse(false);
    }

    @Override
    public void onUnpaid(UUID referenceId, UUID chargeId) {
        repository.findForUpdate(referenceId).ifPresent(sale -> sale.chargeUnpaid(chargeId));
    }
}
