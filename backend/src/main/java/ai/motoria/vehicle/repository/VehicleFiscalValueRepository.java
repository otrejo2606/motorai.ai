package ai.motoria.vehicle.repository;

import ai.motoria.common.persistence.AuditSubject;
import ai.motoria.vehicle.domain.FiscalValueSource;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Fiscal values of the vehicles (vehicle.vehicle_fiscal_value, V110). Internal data: only the aggregated statistics and
 * the notary read it. One row per vehicle, source and day.
 */
@ApplicationScoped
public class VehicleFiscalValueRepository {

    @Inject
    EntityManager entityManager;

    /**
     * Fiscal value of a vehicle in force for the statistics: the most recent day, and on the same day the notary before
     * Credid before the demo.
     *
     * @param brand     registry brand of the vehicle (attribute BRAND), null when absent
     * @param model     registry model (attribute MODEL), null when absent
     * @param modelYear registry year (attribute YEAR) when it is a number, null otherwise
     */
    public record LatestFiscalValue(UUID vehicleId, BigDecimal amountCrc, FiscalValueSource source, LocalDate observedOn,
                                    String brand, String model, Integer modelYear) {
    }

    /** Stores the value of the day for that source, replacing the one already stored that day. */
    public void upsert(UUID vehicleId, BigDecimal amountCrc, FiscalValueSource source, LocalDate observedOn,
                       String reference) {
        Instant now = Instant.now();
        String subject = AuditSubject.current();
        entityManager.createNativeQuery("""
                        INSERT INTO vehicle.vehicle_fiscal_value (id, vehicle_id, amount_crc, source, observed_on,
                            reference, created_at, created_by, updated_at, updated_by)
                        VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?7, ?8)
                        ON CONFLICT (vehicle_id, source, observed_on) DO UPDATE
                            SET amount_crc = EXCLUDED.amount_crc, reference = EXCLUDED.reference,
                                updated_at = EXCLUDED.updated_at, updated_by = EXCLUDED.updated_by""")
                .setParameter(1, UUID.randomUUID())
                .setParameter(2, vehicleId)
                .setParameter(3, amountCrc)
                .setParameter(4, source.name())
                .setParameter(5, observedOn)
                .setParameter(6, reference == null || reference.length() <= 80 ? reference : reference.substring(0, 80))
                .setParameter(7, now)
                .setParameter(8, subject)
                .executeUpdate();
    }

    @SuppressWarnings("unchecked")
    public List<LatestFiscalValue> latestPerVehicle(String countryCode) {
        List<Object[]> rows = entityManager.createNativeQuery("""
                        SELECT DISTINCT ON (f.vehicle_id) f.vehicle_id, f.amount_crc, f.source, f.observed_on,
                               (SELECT a.attr_value FROM vehicle.vehicle_attribute a
                                 WHERE a.vehicle_id = f.vehicle_id AND a.attr_key = 'BRAND'),
                               (SELECT a.attr_value FROM vehicle.vehicle_attribute a
                                 WHERE a.vehicle_id = f.vehicle_id AND a.attr_key = 'MODEL'),
                               (SELECT a.attr_value FROM vehicle.vehicle_attribute a
                                 WHERE a.vehicle_id = f.vehicle_id AND a.attr_key = 'YEAR')
                        FROM vehicle.vehicle_fiscal_value f
                        JOIN vehicle.vehicle v ON v.id = f.vehicle_id
                        WHERE v.country_code = ?1
                        ORDER BY f.vehicle_id, f.observed_on DESC,
                                 CASE f.source WHEN 'NOTARY' THEN 0 WHEN 'CREDID' THEN 1 ELSE 2 END""")
                .setParameter(1, countryCode)
                .getResultList();
        List<LatestFiscalValue> values = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            values.add(new LatestFiscalValue((UUID) row[0], (BigDecimal) row[1],
                    FiscalValueSource.valueOf((String) row[2]), toLocalDate(row[3]), (String) row[4],
                    (String) row[5], year((String) row[6])));
        }
        return values;
    }

    static Integer year(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        int dot = trimmed.indexOf('.');
        if (dot > 0) {
            trimmed = trimmed.substring(0, dot);
        }
        try {
            int year = Integer.parseInt(trimmed);
            return year >= 1900 && year <= 2100 ? year : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static LocalDate toLocalDate(Object value) {
        if (value instanceof LocalDate date) {
            return date;
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        return value == null ? null : LocalDate.parse(value.toString());
    }
}
