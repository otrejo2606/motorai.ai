package ai.motoria.postgres;

import io.quarkus.test.junit.QuarkusTestProfile;

import java.util.HashMap;
import java.util.Map;

/**
 * Settings shared by the tests against a real PostgreSQL (JUnit tag {@value #TAG}, audit finding 9). They are left out
 * of the normal {@code mvn test} (surefire excludes the tag) and run with {@code backend/scripts/it-postgres.sh}, which
 * starts a temporary PostgreSQL 16 and exports {@code MOTORIA_IT_DB_URL}, {@code MOTORIA_IT_DB_USER} and
 * {@code MOTORIA_IT_DB_PASSWORD}.
 */
public final class PostgresIt {

    public static final String TAG = "postgres";
    public static final String URL_VARIABLE = "MOTORIA_IT_DB_URL";

    private PostgresIt() {
    }

    public static String url() {
        String url = System.getenv(URL_VARIABLE);
        if (url == null || url.isBlank()) {
            throw new IllegalStateException(URL_VARIABLE + " is not set: run backend/scripts/it-postgres.sh");
        }
        String database = databaseOf(url);
        if (!database.endsWith("_it")) {
            // Never a real database by mistake: the tests migrate it and write rows.
            throw new IllegalStateException(URL_VARIABLE + " must name a database ending in _it, not " + database);
        }
        return url;
    }

    public static String user() {
        return System.getenv().getOrDefault("MOTORIA_IT_DB_USER", "postgres");
    }

    public static String password() {
        return System.getenv().getOrDefault("MOTORIA_IT_DB_PASSWORD", "");
    }

    static String databaseOf(String url) {
        return url.replaceAll("[?].*$", "").replaceAll("^.*/", "");
    }

    /** The same server, another database (the seeds of the demo get their own). */
    static String urlOfDatabase(String database) {
        String url = url();
        String query = url.contains("?") ? url.substring(url.indexOf('?')) : "";
        String base = url.replaceAll("[?].*$", "");
        return base.substring(0, base.lastIndexOf('/') + 1) + database + query;
    }

    /**
     * The application with Hibernate ORM and Flyway active on the real database: Flyway applies every migration at
     * start (the real one, as in production) and the repositories run their JPQL and native SQL for real. Everything
     * else stays as in the test profile (no OIDC, no broker, jobs off).
     */
    public static class Profile implements QuarkusTestProfile {

        @Override
        public Map<String, String> getConfigOverrides() {
            Map<String, String> overrides = new HashMap<>();
            String configured = System.getenv(URL_VARIABLE);
            if (configured == null || configured.isBlank()) {
                // Quarkus reads the profile while JUnit discovers the classes, also in the normal `mvn test`, where
                // these tests are excluded by tag and never start: nothing to override there, and nothing to fail.
                return overrides;
            }
            overrides.put("quarkus.datasource.jdbc.url", url());
            overrides.put("quarkus.datasource.username", user());
            overrides.put("quarkus.datasource.password", password());
            overrides.put("quarkus.hibernate-orm.active", "true");
            overrides.put("quarkus.flyway.active", "true");
            overrides.put("quarkus.flyway.migrate-at-start", "true");
            // The daily rate is read from fx.daily_rate, as in production.
            overrides.put("motoria.fx.daily-rate.enabled", "true");
            return overrides;
        }

        @Override
        public String getConfigProfile() {
            return "test";
        }
    }
}
