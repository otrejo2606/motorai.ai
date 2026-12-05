package ai.motoria.certification.service;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Expires certificates whose validity ended and tells the listing (F2 design D8). Search and detail also compare the
 * validity with the current time, so a missed run never shows an expired level.
 */
@ApplicationScoped
public class CertificationExpiryJob {

    private static final int BATCH = 200;

    @Inject
    CertificationService certificationService;

    @ConfigProperty(name = "motoria.certification.expiry.enabled", defaultValue = "false")
    boolean enabled;

    @Scheduled(every = "{motoria.certification.expiry.every:1h}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void run() {
        if (!enabled) {
            return;
        }
        int expired;
        do {
            expired = certificationService.expireDue(BATCH);
        } while (expired == BATCH);
    }
}
