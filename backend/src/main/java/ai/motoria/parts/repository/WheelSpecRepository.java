package ai.motoria.parts.repository;

import ai.motoria.parts.domain.WheelSpec;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class WheelSpecRepository implements PanacheRepositoryBase<WheelSpec, UUID> {

    /** The data of a catalog model for a year (a car without year takes the most recent range). */
    public Optional<WheelSpec> find(String makeCode, String modelCode, Integer year) {
        if (makeCode == null || modelCode == null) {
            return Optional.empty();
        }
        return list("make = ?1 and model = ?2 order by yearTo desc, yearFrom desc",
                makeCode.toUpperCase(Locale.ROOT), modelCode.toUpperCase(Locale.ROOT)).stream()
                .filter(spec -> spec.covers(year)).findFirst();
    }

    public List<WheelSpec> all() {
        return list("order by make, model, yearFrom");
    }
}
