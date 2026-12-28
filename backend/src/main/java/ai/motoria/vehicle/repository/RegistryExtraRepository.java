package ai.motoria.vehicle.repository;

import ai.motoria.common.persistence.AuditSubject;
import ai.motoria.vehicle.domain.RegistryExtraKey;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Optional registry data of the «Informe Motoria» (vehicle.registry_extra, V115): one row per vehicle and datum, the
 * latest registry answer replaces the previous one. Fixed statements with positional parameters.
 */
@ApplicationScoped
public class RegistryExtraRepository {

    public static final String SOURCE_CREDID = "CREDID";

    @Inject
    EntityManager entityManager;

    public record StoredExtra(RegistryExtraKey key, String value, String source, Instant observedAt) {
    }

    public void upsert(UUID vehicleId, RegistryExtraKey key, String value, String source, Instant observedAt) {
        Instant now = Instant.now();
        entityManager.createNativeQuery("""
                        INSERT INTO vehicle.registry_extra (vehicle_id, extra_key, extra_value, source, observed_at,
                            created_at, created_by, updated_at, updated_by)
                        VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?6, ?7)
                        ON CONFLICT (vehicle_id, extra_key) DO UPDATE
                            SET extra_value = EXCLUDED.extra_value, source = EXCLUDED.source,
                                observed_at = EXCLUDED.observed_at, updated_at = EXCLUDED.updated_at,
                                updated_by = EXCLUDED.updated_by""")
                .setParameter(1, vehicleId)
                .setParameter(2, key.name())
                .setParameter(3, value.length() <= 1000 ? value : value.substring(0, 1000))
                .setParameter(4, source)
                .setParameter(5, observedAt)
                .setParameter(6, now)
                .setParameter(7, AuditSubject.current())
                .executeUpdate();
    }

    @SuppressWarnings("unchecked")
    public List<StoredExtra> listByVehicle(UUID vehicleId) {
        List<Object[]> rows = entityManager.createNativeQuery("""
                        SELECT extra_key, extra_value, source, observed_at FROM vehicle.registry_extra
                        WHERE vehicle_id = ?1 ORDER BY extra_key""")
                .setParameter(1, vehicleId)
                .getResultList();
        List<StoredExtra> extras = new ArrayList<>();
        for (Object[] row : rows) {
            RegistryExtraKey key;
            try {
                key = RegistryExtraKey.valueOf((String) row[0]);
            } catch (IllegalArgumentException exception) {
                continue;
            }
            extras.add(new StoredExtra(key, (String) row[1], (String) row[2], toInstant(row[3])));
        }
        return extras;
    }

    private static Instant toInstant(Object value) {
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof java.time.OffsetDateTime offset) {
            return offset.toInstant();
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toInstant();
        }
        return null;
    }
}
