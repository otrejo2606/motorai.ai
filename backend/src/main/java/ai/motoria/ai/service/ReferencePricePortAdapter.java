package ai.motoria.ai.service;

import ai.motoria.common.port.ReferencePricePort;
import ai.motoria.ai.repository.ReferencePriceRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static ai.motoria.common.persistence.NativeRows.decimal;
import static ai.motoria.common.persistence.NativeRows.localDate;
import static ai.motoria.common.persistence.NativeRows.text;

/**
 * Reference prices in force of a model and year for the price guide (add-bluebook): price, currency, declared source
 * and date of the source. Never who loaded them nor their notes.
 */
@ApplicationScoped
public class ReferencePricePortAdapter implements ReferencePricePort {

    @Inject
    ReferencePriceRepository referencePriceRepository;

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public List<Reference> inForce(String countryCode, String catalogModelCode, String brand, String model,
                                   int modelYear, LocalDate today) {
        List<Object[]> rows = referencePriceRepository.getEntityManager().createNativeQuery("""
                        SELECT r.price, r.currency, r.source_name, r.source_date
                        FROM ai.reference_price r
                        WHERE r.country_code = :country AND r.active AND r.price > 0 AND r.model_year = :year
                          AND :today BETWEEN r.valid_from AND r.valid_until
                          AND (r.catalog_model_code = :modelCode
                               OR (r.catalog_model_code IS NULL AND lower(r.brand) = :brand AND lower(r.model) = :model))
                        ORDER BY r.source_date DESC, r.id""")
                .setParameter("country", countryCode)
                .setParameter("year", modelYear)
                .setParameter("today", today)
                .setParameter("modelCode", catalogModelCode == null ? "" : catalogModelCode)
                .setParameter("brand", lower(brand))
                .setParameter("model", lower(model))
                .setMaxResults(200)
                .getResultList();
        List<Reference> references = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            references.add(new Reference(decimal(row[0]), text(row[1]), text(row[2]), localDate(row[3])));
        }
        return references;
    }

    private static String lower(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
