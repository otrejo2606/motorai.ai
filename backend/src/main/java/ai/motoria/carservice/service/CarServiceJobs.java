package ai.motoria.carservice.service;

import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;


/**
 * add-servicios-carro: every few minutes, closes the quote requests past their deadline and releases the bookings
 * whose payment hold ended (the payment module also tells when a charge expires; this covers a purchase whose charge
 * was closed from an order).
 */
@ApplicationScoped
public class CarServiceJobs {

    @Inject
    QuoteService quoteService;

    @Inject
    CarServicePayments payments;

    @ConfigProperty(name = "motoria.carservice.jobs.enabled", defaultValue = "true")
    boolean enabled;

    @Scheduled(every = "{motoria.carservice.jobs.every}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void run() {
        if (!enabled) {
            return;
        }
        int closed = quoteService.expire();
        int released = payments.releaseExpiredHolds();
        if (closed + released > 0) {
            Log.infov("services.job closed_requests={0} released_bookings={1}", closed, released);
        }
    }
}
