package ai.motoria.listing.service;

import ai.motoria.common.port.MarketPriceSample;
import ai.motoria.common.port.MarketPriceSamplePort;
import ai.motoria.common.port.MarketPriceSource;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.List;

import static ai.motoria.common.persistence.NativeRows.decimal;
import static ai.motoria.common.persistence.NativeRows.integer;
import static ai.motoria.common.persistence.NativeRows.localDate;
import static ai.motoria.common.persistence.NativeRows.text;
import static ai.motoria.common.persistence.NativeRows.uuid;

/**
 * Published prices for the fiscal value statistics (add-valor-fiscal-estadisticas, D3): every PUBLISHED or SOLD listing
 * of the country with its vehicle, brand, model, year and body type. The statistics keep the most recent per vehicle.
 */
@ApplicationScoped
public class ListingPriceSampleAdapter implements MarketPriceSamplePort {

    @Inject
    ListingRepository listingRepository;

    @Override
    public MarketPriceSource source() {
        return MarketPriceSource.LISTING;
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<MarketPriceSample> samples(String countryCode) {
        List<Object[]> rows = listingRepository.getEntityManager().createNativeQuery("""
                        SELECT l.id, l.vehicle_id, l.brand, l.model, l.model_year, l.body_type, l.price, l.currency,
                               (coalesce(l.sold_at, l.published_at, l.created_at) AT TIME ZONE 'America/Costa_Rica')::date
                        FROM listing.listing l
                        WHERE l.country_code = ?1 AND l.status IN ('PUBLISHED', 'SOLD') AND l.price > 0""")
                .setParameter(1, countryCode)
                .getResultList();
        List<MarketPriceSample> samples = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            samples.add(new MarketPriceSample(MarketPriceSource.LISTING, uuid(row[1]), uuid(row[0]), text(row[2]),
                    text(row[3]), integer(row[4]), text(row[5]), decimal(row[6]), text(row[7]), localDate(row[8])));
        }
        return samples;
    }
}
