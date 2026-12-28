package ai.motoria.promotion.service;

import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.promotion.exception.PromotionErrorCodes;
import io.quarkus.logging.Log;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Optional;

/**
 * The render worker of the videos (add-videos-redes) proves itself with a shared secret of at least 32 characters in
 * the {@value #HEADER} header, compared in constant time. Without a configured secret the worker endpoints refuse
 * everything.
 */
@ApplicationScoped
public class VideoWorkerAuth {

    public static final String HEADER = "X-Motoria-Worker-Token";
    static final int MIN_LENGTH = 32;

    @ConfigProperty(name = "motoria.promotion.video.worker-secret")
    Optional<String> secret;

    private byte[] expected;

    @PostConstruct
    void init() {
        expected = secret.filter(value -> value.length() >= MIN_LENGTH)
                .map(value -> value.getBytes(StandardCharsets.UTF_8)).orElse(null);
        if (expected == null) {
            Log.info("motoria.promotion.video.worker-secret is not set: the video worker endpoints are disabled");
        }
    }

    public void check(String token) {
        if (expected == null || token == null
                || !MessageDigest.isEqual(expected, token.getBytes(StandardCharsets.UTF_8))) {
            throw new ForbiddenOperationException(PromotionErrorCodes.SOCIAL_VIDEO_WORKER_UNAUTHORIZED,
                    "Invalid worker token");
        }
    }
}
