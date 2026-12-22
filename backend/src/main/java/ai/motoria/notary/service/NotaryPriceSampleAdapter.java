package ai.motoria.notary.service;

import ai.motoria.common.port.MarketPriceSample;
import ai.motoria.common.port.MarketPriceSamplePort;
import ai.motoria.common.port.MarketPriceSource;
import ai.motoria.notary.repository.TransferRequestRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.List;

import static ai.motoria.common.persistence.NativeRows.decimal;
import static ai.motoria.common.persistence.NativeRows.localDate;
import static ai.motoria.common.persistence.NativeRows.uuid;

/**
 * Closing prices of the notarial files (add-valor-fiscal-estadisticas, D3): the price the notary confirmed in the terms
 * of every file that was not cancelled. In colones: it is the base of the deed and of the expenses.
 */
@ApplicationScoped
public class NotaryPriceSampleAdapter implements MarketPriceSamplePort {

    @Inject
    TransferRequestRepository transferRequestRepository;

    @Override
    public MarketPriceSource source() {
        return MarketPriceSource.CLOSING;
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<MarketPriceSample> samples(String countryCode) {
        List<Object[]> rows = transferRequestRepository.getEntityManager().createNativeQuery("""
                        SELECT t.vehicle_id, t.listing_id, t.agreed_price,
                               (t.updated_at AT TIME ZONE 'America/Costa_Rica')::date
                        FROM notary.transfer_request t
                        WHERE t.country_code = ?1 AND t.status <> 'CANCELLED' AND t.agreed_price > 0""")
                .setParameter(1, countryCode)
                .getResultList();
        List<MarketPriceSample> samples = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            samples.add(new MarketPriceSample(MarketPriceSource.CLOSING, uuid(row[0]), uuid(row[1]), null, null, null,
                    null, decimal(row[2]), "CRC", localDate(row[3])));
        }
        return samples;
    }
}
