package ai.motoria.highend.repository;

import ai.motoria.highend.domain.SegmentSettings;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class SegmentSettingsRepository implements PanacheRepositoryBase<SegmentSettings, Short> {

    /** The row of the migration; the defaults if it was removed by hand. */
    public SegmentSettings current() {
        return findByIdOptional(SegmentSettings.SINGLETON).orElseGet(SegmentSettings::defaults);
    }
}
