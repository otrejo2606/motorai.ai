package ai.motoria.ai.service;

import ai.motoria.ai.repository.ReferencePriceRepository;
import ai.motoria.common.port.MarketPriceSample;
import ai.motoria.common.port.MarketPriceSamplePort;
import ai.motoria.common.port.MarketPriceSource;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.List;

import static ai.motoria.common.persistence.NativeRows.decimal;
import static ai.motoria.common.persistence.NativeRows.integer;
import static ai.motoria.common.persistence.NativeRows.localDate;
import static ai.motoria.common.persistence.NativeRows.text;

/**
 * Reference prices for the fiscal value statistics (add-valor-fiscal-estadisticas, D3): the active ones in force today,
 * by brand, model and year (no vehicle; the statistics match them with the fiscal values).
 */
@ApplicationScoped
public class ReferencePriceSampleAdapter implements MarketPriceSamplePort {

    @Inject
    ReferencePriceRepository referencePriceRepository;

    @Override
    public MarketPriceSource source() {
        return MarketPriceSource.REFERENCE;
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<MarketPriceSample> samples(String countryCode) {
        List<Object[]> rows = referencePriceRepository.getEntityManager().createNativeQuery("""
                        SELECT r.brand, r.model, r.model_year, r.price, r.currency, r.valid_from
                        FROM ai.reference_price r
                        WHERE r.country_code = ?1 AND r.active AND r.price > 0
                          AND current_date BETWEEN r.valid_from AND r.valid_until""")
                .setParameter(1, countryCode)
                .getResultList();
        List<MarketPriceSample> samples = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            samples.add(new MarketPriceSample(MarketPriceSource.REFERENCE, null, null, text(row[0]), text(row[1]),
                    integer(row[2]), null, decimal(row[3]), text(row[4]), localDate(row[5])));
        }
        return samples;
    }
}
