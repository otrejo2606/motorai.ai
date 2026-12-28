package ai.motoria.assistedsale.service;

import ai.motoria.assistedsale.repository.AssistedSaleRepository;
import ai.motoria.common.port.MarketPriceSample;
import ai.motoria.common.port.MarketPriceSamplePort;
import ai.motoria.common.port.MarketPriceSource;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.List;

import static ai.motoria.common.persistence.NativeRows.decimal;
import static ai.motoria.common.persistence.NativeRows.localDate;
import static ai.motoria.common.persistence.NativeRows.text;
import static ai.motoria.common.persistence.NativeRows.uuid;

/**
 * Closing prices of the assisted sales (add-valor-fiscal-estadisticas, D3): the documented final price of every CLOSED
 * sale, by listing (the statistics find the vehicle through the listing). The assisted sale is only offered in Costa
 * Rica, so the country is not filtered here.
 */
@ApplicationScoped
public class AssistedSalePriceSampleAdapter implements MarketPriceSamplePort {

    @Inject
    AssistedSaleRepository assistedSaleRepository;

    @Override
    public MarketPriceSource source() {
        return MarketPriceSource.CLOSING;
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<MarketPriceSample> samples(String countryCode) {
        if (!"CR".equals(countryCode)) {
            return List.of();
        }
        List<Object[]> rows = assistedSaleRepository.getEntityManager().createNativeQuery("""
                        SELECT s.listing_id, s.final_price, coalesce(s.final_currency, 'CRC'),
                               (s.closed_at AT TIME ZONE 'America/Costa_Rica')::date
                        FROM assisted_sale.sale_request s
                        WHERE s.status = 'CLOSED' AND s.final_price > 0 AND s.closed_at IS NOT NULL""")
                .getResultList();
        List<MarketPriceSample> samples = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            samples.add(new MarketPriceSample(MarketPriceSource.CLOSING, null, uuid(row[0]), null, null, null, null,
                    decimal(row[1]), text(row[2]), localDate(row[3])));
        }
        return samples;
    }
}
