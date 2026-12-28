package ai.motoria.postgres;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.transaction.Transactional;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.persister.collection.AbstractCollectionPersister;
import org.hibernate.persister.entity.AbstractEntityPersister;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every entity against the schema that Flyway really builds (audit finding 9): a table or column that an entity maps
 * and no migration creates fails here, with the whole list, instead of at the first request of the demo. The other way
 * round too: a NOT NULL column without default that the entity does not write breaks every insert.
 * <p>
 * Names only: the column types are not compared (Hibernate's own validation stops at the first difference and rejects
 * harmless ones such as an Integer on a smallint).
 */
@QuarkusTest
@TestProfile(PostgresIt.Profile.class)
@Tag(PostgresIt.TAG)
class SchemaMappingPostgresTest {

    @Inject
    EntityManagerFactory entityManagerFactory;

    @Inject
    EntityManager entityManager;

    @Test
    @Transactional
    void everyMappedTableAndColumnExistsAndEveryRequiredColumnIsMapped() {
        Map<String, Set<String>> schema = new HashMap<>();
        Map<String, Set<String>> required = new HashMap<>();
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery("SELECT table_schema || '.' || table_name, column_name,"
                + " is_nullable = 'NO' AND column_default IS NULL AND is_identity = 'NO' AND is_generated = 'NEVER'"
                + " FROM information_schema.columns"
                + " WHERE table_schema NOT IN ('pg_catalog', 'information_schema')").getResultList();
        for (Object[] row : rows) {
            schema.computeIfAbsent((String) row[0], key -> new HashSet<>()).add((String) row[1]);
            if (Boolean.TRUE.equals(row[2])) {
                required.computeIfAbsent((String) row[0], key -> new HashSet<>()).add((String) row[1]);
            }
        }

        Map<String, Set<String>> mapped = new HashMap<>();
        SessionFactoryImplementor factory = entityManagerFactory.unwrap(SessionFactoryImplementor.class);
        factory.getMappingMetamodel().forEachEntityDescriptor(descriptor -> {
            AbstractEntityPersister persister = (AbstractEntityPersister) descriptor;
            Set<String> columns = mapped.computeIfAbsent(table(persister.getTableName()), key -> new HashSet<>());
            add(columns, persister.getIdentifierColumnNames());
            for (String property : persister.getPropertyNames()) {
                add(columns, persister.getPropertyColumnNames(property));
            }
        });
        factory.getMappingMetamodel().forEachCollectionDescriptor(descriptor -> {
            if (descriptor instanceof AbstractCollectionPersister persister && !persister.isOneToMany()) {
                Set<String> columns = mapped.computeIfAbsent(table(persister.getTableName()), key -> new HashSet<>());
                add(columns, persister.getKeyColumnNames());
                add(columns, persister.getElementColumnNames());
                if (persister.hasIndex()) {
                    add(columns, persister.getIndexColumnNames());
                }
            }
        });
        assertTrue(mapped.size() > 100, "the entities of every module are mapped: " + mapped.size());

        Set<String> missing = new TreeSet<>();
        Set<String> unmappedRequired = new TreeSet<>();
        mapped.forEach((table, columns) -> {
            Set<String> real = schema.get(table);
            if (real == null) {
                missing.add(table + " (table)");
                return;
            }
            columns.stream().filter(column -> !real.contains(column)).forEach(column -> missing.add(table + "." + column));
            required.getOrDefault(table, Set.of()).stream().filter(column -> !columns.contains(column))
                    .forEach(column -> unmappedRequired.add(table + "." + column));
        });
        assertEquals(Set.of(), missing, "mapped by an entity but not created by any migration");
        assertEquals(Set.of(), unmappedRequired,
                "NOT NULL without default and not written by its entity: every insert through the entity fails");
    }

    private static String table(String name) {
        String plain = name.replace("\"", "").toLowerCase(Locale.ROOT);
        return plain.contains(".") ? plain : "public." + plain;
    }

    private static void add(Set<String> columns, String[] names) {
        if (names == null) {
            return;
        }
        for (String name : names) {
            // A formula has no column.
            if (name != null) {
                columns.add(name.replace("\"", "").toLowerCase(Locale.ROOT));
            }
        }
    }
}
