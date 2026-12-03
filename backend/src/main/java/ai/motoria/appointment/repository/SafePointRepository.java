package ai.motoria.appointment.repository;

import ai.motoria.appointment.domain.SafePoint;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Persistence only. Fixed query fragments with named parameters (no request text in the query).
 */
@ApplicationScoped
public class SafePointRepository implements PanacheRepositoryBase<SafePoint, UUID> {

    public List<SafePoint> listByCountry(String countryCode, boolean onlyActive) {
        Sort sort = Sort.ascending("province").and("name");
        if (onlyActive) {
            return list("countryCode = :country and active = true", sort, Parameters.with("country", countryCode));
        }
        return list("countryCode = :country", sort, Parameters.with("country", countryCode));
    }

    /** Same name in the country, case ignored, on another point (unique index ux_safe_point_name). */
    public boolean nameTaken(String countryCode, String name, UUID excludedId) {
        return count("countryCode = :country and lower(name) = :name and id <> :id",
                Parameters.with("country", countryCode)
                        .and("name", name.toLowerCase(Locale.ROOT))
                        .and("id", excludedId == null ? new UUID(0L, 0L) : excludedId)) > 0;
    }
}
