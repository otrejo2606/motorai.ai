package ai.motoria.notary.service;

import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.event.NotaryEventProducer;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Daily job (design D6): marks the ACTIVE notaries with a lapsed credential (DNN habilitation, Colegio standing, digital
 * signature or liability policy) and publishes notary.credentials.lapsed once per lapse. It does not decide anything:
 * {@code NotaryApplication.isAssignable(date)} is always computed with the date, so a lapsed notary is not assignable
 * even before the job runs.
 */
@ApplicationScoped
public class NotaryExpiryJob {

    @Inject
    NotaryApplicationRepository applicationRepository;

    @Inject
    NotaryEventProducer events;

    @Inject
    NotarySettings settings;

    @ConfigProperty(name = "motoria.notary.expiry-job.enabled", defaultValue = "true")
    boolean enabled;

    @Scheduled(cron = "{motoria.notary.expiry-job.cron:0 15 6 * * ?}", timeZone = "America/Costa_Rica",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    @Transactional
    void markLapsedNotaries() {
        if (!enabled) {
            return;
        }
        int marked = markLapsed(settings.today(), Instant.now());
        if (marked > 0) {
            Log.infov("Notary expiry job | lapsed={0}", marked);
        }
    }

    /**
     * @return how many notaries were marked as lapsed in this run
     */
    int markLapsed(LocalDate today, Instant now) {
        List<NotaryApplication> candidates = applicationRepository.listActiveLapsedNotMarked(today);
        int marked = 0;
        for (NotaryApplication application : candidates) {
            if (application.refreshLapse(today, now)) {
                events.credentialsLapsed(application, application.lapsedCredentials(today));
                marked++;
            }
        }
        return marked;
    }
}
