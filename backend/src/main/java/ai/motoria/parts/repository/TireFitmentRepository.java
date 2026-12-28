package ai.motoria.parts.repository;

import ai.motoria.parts.domain.TireFitment;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class TireFitmentRepository implements PanacheRepositoryBase<TireFitment, UUID> {

    /** Factory size of a make, model and year (case-insensitive; the model may be the start of a longer name). */
    public Optional<String> sizeFor(String make, String model, Integer year) {
        if (make == null || model == null || year == null) {
            return Optional.empty();
        }
        String m = make.strip().toUpperCase(Locale.ROOT);
        String mo = model.strip().toUpperCase(Locale.ROOT);
        return find("upper(make) = ?1 and (upper(model) = ?2 or ?2 like concat(upper(model), ' %')) "
                + "and yearFrom <= ?3 and yearTo >= ?3", m, mo, year).firstResultOptional().map(TireFitment::getTireSize);
    }
}
