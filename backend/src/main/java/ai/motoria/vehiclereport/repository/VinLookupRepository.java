package ai.motoria.vehiclereport.repository;

import ai.motoria.common.persistence.AuditSubject;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Cache of the VIN decoding and recalls (vehiclereport.vin_lookup, V115): one row per VIN, so the same VIN is not asked
 * again until it expires. Fixed statements with positional parameters; the upsert makes two simultaneous first reads
 * harmless.
 */
@ApplicationScoped
public class VinLookupRepository {

    @Inject
    EntityManager entityManager;

    /**
     * @param decoded normalized JSON of the decoded vehicle; null unless decodeOutcome is DECODED
     * @param recalls normalized JSON list of the recalls; null unless recallsOutcome is FOUND
     */
    public record StoredLookup(String vin, String provider, String decodeOutcome, String decoded,
                               String recallsOutcome, String recalls, Instant fetchedAt, Instant expiresAt) {

        public boolean freshAt(Instant now) {
            return expiresAt != null && expiresAt.isAfter(now);
        }
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public Optional<StoredLookup> find(String vin) {
        List<Object[]> rows = entityManager.createNativeQuery("""
                        SELECT vin, provider, decode_outcome, decoded, recalls_outcome, recalls, fetched_at, expires_at
                        FROM vehiclereport.vin_lookup WHERE vin = ?1""")
                .setParameter(1, vin)
                .getResultList();
        return rows.stream().findFirst().map(row -> new StoredLookup((String) row[0], (String) row[1],
                (String) row[2], (String) row[3], (String) row[4], (String) row[5], toInstant(row[6]),
                toInstant(row[7])));
    }

    @Transactional
    public void store(StoredLookup lookup) {
        Instant now = Instant.now();
        entityManager.createNativeQuery("""
                        INSERT INTO vehiclereport.vin_lookup (vin, provider, decode_outcome, decoded, recalls_outcome,
                            recalls, fetched_at, expires_at, created_at, created_by, updated_at, updated_by)
                        VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?9, ?10)
                        ON CONFLICT (vin) DO UPDATE
                            SET provider = EXCLUDED.provider, decode_outcome = EXCLUDED.decode_outcome,
                                decoded = EXCLUDED.decoded, recalls_outcome = EXCLUDED.recalls_outcome,
                                recalls = EXCLUDED.recalls, fetched_at = EXCLUDED.fetched_at,
                                expires_at = EXCLUDED.expires_at, updated_at = EXCLUDED.updated_at,
                                updated_by = EXCLUDED.updated_by""")
                .setParameter(1, lookup.vin())
                .setParameter(2, lookup.provider())
                .setParameter(3, lookup.decodeOutcome())
                .setParameter(4, lookup.decoded())
                .setParameter(5, lookup.recallsOutcome())
                .setParameter(6, lookup.recalls())
                .setParameter(7, lookup.fetchedAt())
                .setParameter(8, lookup.expiresAt())
                .setParameter(9, now)
                .setParameter(10, AuditSubject.current())
                .executeUpdate();
    }

    /** Keeps the stored answer and only moves the moment it may be asked again (the provider failed now). */
    @Transactional
    public void postpone(String vin, Instant expiresAt) {
        entityManager.createNativeQuery(
                        "UPDATE vehiclereport.vin_lookup SET expires_at = ?2, updated_at = ?3 WHERE vin = ?1")
                .setParameter(1, vin)
                .setParameter(2, expiresAt)
                .setParameter(3, Instant.now())
                .executeUpdate();
    }

    /** Calls made to a provider since a moment (daily budget). */
    @Transactional
    public long countFetchedSince(String provider, Instant since) {
        Object count = entityManager.createNativeQuery(
                        "SELECT count(*) FROM vehiclereport.vin_lookup WHERE provider = ?1 AND fetched_at >= ?2")
                .setParameter(1, provider)
                .setParameter(2, since)
                .getSingleResult();
        return count instanceof Number number ? number.longValue() : 0L;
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
