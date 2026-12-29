package ai.motoria.common.security;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.jar.JarFile;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the minimum versions that close audit finding A1 (vulnerable backend components): if a dependency change
 * brings one of these libraries back below the patched version, the build fails. The minimums and the reasons are in
 * backend/SECURITY-DEPENDENCIES.md.
 */
class DependencySecurityVersionsTest {

    @Test
    void quarkusRuntimeIsAtLeastThePatchedLts() {
        // CVE-2026-50559 / CVE-2026-39852 (quarkus-vertx-http), CVE-2025-1247 (quarkus-rest), CVE-2025-49574.
        assertAtLeast("io.quarkus:quarkus-vertx-http", io.quarkus.vertx.http.runtime.VertxHttpRecorder.class, "3.27.4.1");
        assertAtLeast("io.quarkus:quarkus-rest", io.quarkus.resteasy.reactive.server.runtime.ResteasyReactiveRecorder.class,
                "3.27.4.1");
    }

    @Test
    void transitiveLibrariesAreAtLeastThePatchedVersions() {
        assertAtLeast("io.netty:netty-codec-http", io.netty.handler.codec.http.HttpObjectDecoder.class, "4.1.137.Final");
        assertAtLeast("io.netty:netty-handler", io.netty.handler.ssl.SslHandler.class, "4.1.137.Final");
        assertAtLeast("com.fasterxml.jackson.core:jackson-databind", com.fasterxml.jackson.databind.ObjectMapper.class,
                "2.21.7");
        assertAtLeast("com.fasterxml.jackson.core:jackson-core", com.fasterxml.jackson.core.JsonFactory.class, "2.21.7");
        assertAtLeast("com.rabbitmq:amqp-client", com.rabbitmq.client.ConnectionFactory.class, "5.36.1");
        assertAtLeast("org.postgresql:postgresql", org.postgresql.Driver.class, "42.7.12");
        assertAtLeast("io.micrometer:micrometer-core", io.micrometer.core.instrument.MeterRegistry.class, "1.15.12");
        assertAtLeast("io.vertx:vertx-core", io.vertx.core.Vertx.class, "4.5.27");
        assertAtLeast("io.vertx:vertx-web", io.vertx.ext.web.Router.class, "4.5.24");
        assertAtLeast("com.google.guava:guava", com.google.common.collect.ImmutableList.class, "33.7.2");
        assertAtLeast("org.eclipse.parsson:parsson", org.eclipse.parsson.JsonProviderImpl.class, "1.1.8");
        assertAtLeast("com.googlecode.owasp-java-html-sanitizer:owasp-java-html-sanitizer",
                org.owasp.html.HtmlPolicyBuilder.class, "20260101.1");
    }

    private static void assertAtLeast(String coordinates, Class<?> anchor, String minimum) {
        String actual = versionOf(coordinates, anchor);
        assertTrue(compare(actual, minimum) >= 0,
                coordinates + " is " + actual + ", below the patched version " + minimum);
    }

    /** Version from the jar's Maven metadata, else from its manifest (Gradle-built jars such as Micrometer). */
    private static String versionOf(String coordinates, Class<?> anchor) {
        String[] ga = coordinates.split(":");
        URL location = anchor.getProtectionDomain().getCodeSource().getLocation();
        try (JarFile jar = new JarFile(new java.io.File(location.toURI()))) {
            var entry = jar.getEntry("META-INF/maven/" + ga[0] + "/" + ga[1] + "/pom.properties");
            if (entry != null) {
                try (InputStream in = jar.getInputStream(entry)) {
                    Properties properties = new Properties();
                    properties.load(in);
                    String version = properties.getProperty("version");
                    if (version != null) {
                        return version;
                    }
                }
            }
            var manifest = jar.getManifest();
            if (manifest != null) {
                for (String key : List.of("Implementation-Version", "Bundle-Version")) {
                    String version = manifest.getMainAttributes().getValue(key);
                    if (version != null) {
                        return version;
                    }
                }
            }
        } catch (IOException | java.net.URISyntaxException e) {
            throw new IllegalStateException("Cannot read the version of " + coordinates + " from " + location, e);
        }
        throw new IllegalStateException("No version metadata for " + coordinates + " in " + location);
    }

    /** Compares the leading numeric parts ("4.1.139.Final" → 4, 1, 139; "33.7.2-jre" → 33, 7, 2). */
    static int compare(String left, String right) {
        List<Long> a = numbers(left);
        List<Long> b = numbers(right);
        for (int i = 0; i < Math.max(a.size(), b.size()); i++) {
            long x = i < a.size() ? a.get(i) : 0;
            long y = i < b.size() ? b.get(i) : 0;
            if (x != y) {
                return Long.compare(x, y);
            }
        }
        return 0;
    }

    private static List<Long> numbers(String version) {
        List<Long> parts = new ArrayList<>();
        for (String part : version.split("[.\\-]")) {
            if (!part.matches("\\d+")) {
                break;
            }
            parts.add(Long.parseLong(part));
        }
        return parts;
    }
}
