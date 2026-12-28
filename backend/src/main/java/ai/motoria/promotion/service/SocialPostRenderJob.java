package ai.motoria.promotion.service;

import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.List;
import java.util.UUID;

/**
 * Generates the images of the drafts created by a payment (add-promocion-redes, design D3), out of the payment
 * transaction. One transaction per post: one failure does not stop the rest.
 */
@ApplicationScoped
public class SocialPostRenderJob {

    @ConfigProperty(name = "motoria.promotion.jobs.enabled", defaultValue = "true")
    boolean enabled;

    private static final int BATCH = 10;

    @Inject
    ai.motoria.promotion.repository.SocialPostRepository postRepository;

    @Inject
    SocialPostService socialPostService;

    @Scheduled(every = "{motoria.promotion.social.render.every:1m}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void renderPending() {
        if (!enabled) {
            return;
        }
        List<UUID> ids = QuarkusTransaction.requiringNew().call(() -> postRepository.pendingRenderIds(BATCH));
        for (UUID id : ids) {
            try {
                socialPostService.renderPending(id);
            } catch (RuntimeException exception) {
                Log.warnv(exception, "promotion.social.render-job-failed post={0}", id);
            }
        }
    }
}
