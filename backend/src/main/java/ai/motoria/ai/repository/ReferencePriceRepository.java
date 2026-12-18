package ai.motoria.ai.repository;

import ai.motoria.ai.domain.ReferencePrice;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Persistence only, fixed JPQL with named parameters. The lookup of the fair price is served by
 * {@code ix_reference_price_lookup} (V40): country, lower brand, lower model and year, partial on {@code active}, which
 * the literal {@code active = true} of the query implies.
 */
@ApplicationScoped
public class ReferencePriceRepository implements PanacheRepositoryBase<ReferencePrice, UUID> {

    public List<ReferencePrice> listInForce(String countryCode, String brand, String model, String currency,
                                            int yearFrom, int yearTo, LocalDate today) {
        return list("countryCode = :country and lower(brand) = :brand and lower(model) = :model"
                        + " and modelYear between :yearFrom and :yearTo and active = true"
                        + " and currency = :currency and validFrom <= :today and validUntil >= :today",
                Sort.ascending("modelYear").and("id"),
                Parameters.with("country", countryCode)
                        .and("brand", lower(brand))
                        .and("model", lower(model))
                        .and("yearFrom", yearFrom)
                        .and("yearTo", yearTo)
                        .and("currency", currency)
                        .and("today", today));
    }

    /**
     * With a catalog model (add-catalogo-vehiculos, design D7): the references loaded with that model code, plus the
     * references without a code whose brand and model text match (served by {@code ix_reference_price_catalog} of V41
     * and the former lookup index). Without a model code it is {@link #listInForce(String, String, String, String,
     * int, int, LocalDate)}.
     */
    public List<ReferencePrice> listInForce(String countryCode, String brand, String model, String catalogModelCode,
                                            String currency, int yearFrom, int yearTo, LocalDate today) {
        if (catalogModelCode == null || catalogModelCode.isBlank()) {
            return listInForce(countryCode, brand, model, currency, yearFrom, yearTo, today);
        }
        return list("countryCode = :country and (catalogModelCode = :modelCode or (catalogModelCode is null"
                        + " and lower(brand) = :brand and lower(model) = :model))"
                        + " and modelYear between :yearFrom and :yearTo and active = true"
                        + " and currency = :currency and validFrom <= :today and validUntil >= :today",
                Sort.ascending("modelYear").and("id"),
                Parameters.with("country", countryCode)
                        .and("modelCode", catalogModelCode)
                        .and("brand", lower(brand))
                        .and("model", lower(model))
                        .and("yearFrom", yearFrom)
                        .and("yearTo", yearTo)
                        .and("currency", currency)
                        .and("today", today));
    }

    /**
     * Backoffice list of one country, active first, then by brand, model and year; {@code activeOnly} hides history.
     */
    public PanacheQuery<ReferencePrice> page(String countryCode, boolean activeOnly, int page, int size) {
        Sort sort = Sort.descending("active").and("brand").and("model").and("modelYear", Sort.Direction.Descending)
                .and("id");
        if (activeOnly) {
            return find("countryCode = :country and active = true", sort, Parameters.with("country", countryCode))
                    .page(page, size);
        }
        return find("countryCode = :country", sort, Parameters.with("country", countryCode)).page(page, size);
    }

    /**
     * Active references of one declared source (exact name) in one country: the previous load that a monthly refresh
     * of the same source replaces.
     */
    public List<ReferencePrice> listActiveBySource(String countryCode, String sourceName) {
        return list("countryCode = :country and sourceName = :source and active = true", Sort.ascending("id"),
                Parameters.with("country", countryCode).and("source", sourceName));
    }

    static String lower(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
