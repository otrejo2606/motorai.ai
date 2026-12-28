package ai.motoria.common.scheduling;

import io.quarkus.scheduler.Scheduled;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every cron of the backend is written in Costa Rica time (06:15, the 1st of the month...). Without an explicit time
 * zone the scheduler uses the zone of the JVM (UTC in the containers), so the job would run six hours early and the
 * monthly ones could even read the wrong «previous month».
 */
class ScheduledTimeZoneTest {

    @Test
    void everyCronDeclaresTheCostaRicaTimeZone() throws IOException, URISyntaxException, ClassNotFoundException {
        URL marker = ai.motoria.common.exception.MotoriaException.class.getProtectionDomain().getCodeSource()
                .getLocation();
        Path root = Path.of(marker.toURI());
        List<String> classNames = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root.resolve("ai/motoria"))) {
            files.filter(file -> file.toString().endsWith(".class"))
                    .forEach(file -> classNames.add(root.relativize(file).toString()
                            .replace(java.io.File.separatorChar, '.').replaceAll("\\.class$", "")));
        }
        List<String> missing = new ArrayList<>();
        int crons = 0;
        for (String name : classNames) {
            Class<?> type = Class.forName(name, false, getClass().getClassLoader());
            for (Method method : type.getDeclaredMethods()) {
                for (Scheduled scheduled : method.getAnnotationsByType(Scheduled.class)) {
                    if (scheduled.cron().isEmpty()) {
                        continue;
                    }
                    crons++;
                    if (!"America/Costa_Rica".equals(scheduled.timeZone())) {
                        missing.add(type.getSimpleName() + "." + method.getName());
                    }
                }
            }
        }
        assertTrue(crons >= 8, "the scan found the scheduled crons");
        assertEquals(List.of(), missing, "crons without timeZone = America/Costa_Rica");
    }
}
