package ai.motoria.promotion.integration;

import ai.motoria.promotion.domain.SocialNetwork;
import io.quarkus.logging.Log;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Chooses how each network publishes (add-promocion-redes, design D4): {@code manual} (default; the backoffice posts
 * by hand and records the link), {@code meta} for Instagram and Facebook, {@code tiktok} for TikTok. A publisher
 * without its credentials falls back to manual, so a missing secret never breaks the module. Tokens only come from
 * the environment (secrets manager), never from the repository.
 */
@ApplicationScoped
public class SocialPublishers {

    public static final String MANUAL = "manual";

    @ConfigProperty(name = "motoria.promotion.social.instagram.publisher", defaultValue = MANUAL)
    String instagramPublisher;

    @ConfigProperty(name = "motoria.promotion.social.facebook.publisher", defaultValue = MANUAL)
    String facebookPublisher;

    @ConfigProperty(name = "motoria.promotion.social.tiktok.publisher", defaultValue = MANUAL)
    String tiktokPublisher;

    @ConfigProperty(name = "motoria.promotion.social.meta.graph-url", defaultValue = "https://graph.facebook.com/v21.0")
    String metaGraphUrl;

    @ConfigProperty(name = "motoria.promotion.social.meta.page-id")
    Optional<String> metaPageId;

    @ConfigProperty(name = "motoria.promotion.social.meta.ig-user-id")
    Optional<String> metaIgUserId;

    @ConfigProperty(name = "motoria.promotion.social.meta.access-token")
    Optional<String> metaAccessToken;

    @ConfigProperty(name = "motoria.promotion.social.tiktok.api-url", defaultValue = "https://open.tiktokapis.com")
    String tiktokApiUrl;

    @ConfigProperty(name = "motoria.promotion.social.tiktok.access-token")
    Optional<String> tiktokAccessToken;

    @ConfigProperty(name = "motoria.promotion.social.tiktok.privacy-level", defaultValue = "PUBLIC_TO_EVERYONE")
    String tiktokPrivacyLevel;

    private final Map<SocialNetwork, SocialPublisher> publishers = new EnumMap<>(SocialNetwork.class);

    @PostConstruct
    void init() {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        configure(SocialNetwork.INSTAGRAM, instagramPublisher, client);
        configure(SocialNetwork.FACEBOOK, facebookPublisher, client);
        configure(SocialNetwork.TIKTOK, tiktokPublisher, client);
    }

    private void configure(SocialNetwork network, String configured, HttpClient client) {
        String name = configured == null ? MANUAL : configured.trim().toLowerCase(Locale.ROOT);
        switch (name) {
            case "meta" -> {
                if (network == SocialNetwork.TIKTOK) {
                    Log.warnv("promotion.social.publisher.invalid network={0} publisher=meta; using manual", network);
                } else if (present(metaAccessToken)
                        && present(network == SocialNetwork.INSTAGRAM ? metaIgUserId : metaPageId)) {
                    publishers.put(network, new MetaSocialPublisher(client, metaGraphUrl, metaPageId.orElse(null),
                            metaIgUserId.orElse(null), metaAccessToken.get(), 3000));
                } else {
                    Log.warnv("promotion.social.publisher.missing-credentials network={0}; using manual", network);
                }
            }
            case "tiktok" -> {
                if (network != SocialNetwork.TIKTOK) {
                    Log.warnv("promotion.social.publisher.invalid network={0} publisher=tiktok; using manual", network);
                } else if (present(tiktokAccessToken)) {
                    publishers.put(network, new TikTokSocialPublisher(client, tiktokApiUrl, tiktokAccessToken.get(),
                            tiktokPrivacyLevel));
                } else {
                    Log.warnv("promotion.social.publisher.missing-credentials network={0}; using manual", network);
                }
            }
            case MANUAL -> {
            }
            default -> Log.warnv("promotion.social.publisher.unknown network={0}; using manual", network);
        }
    }

    public Optional<SocialPublisher> forNetwork(SocialNetwork network) {
        return Optional.ofNullable(publishers.get(network));
    }

    /** {@code manual}, {@code meta} or {@code tiktok}. */
    public String nameFor(SocialNetwork network) {
        return forNetwork(network).map(SocialPublisher::name).orElse(MANUAL);
    }

    private static boolean present(Optional<String> value) {
        return value.filter(item -> !item.isBlank()).isPresent();
    }
}
