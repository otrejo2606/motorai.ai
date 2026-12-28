package ai.motoria.promotion.service;

import ai.motoria.promotion.domain.PromotionPlan;
import ai.motoria.promotion.domain.SocialNetwork;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Configuration of add-promocion-redes: plan fees (empty: the plan is not offered), networks that get a draft for each
 * paid placement, hashtags and the public portal URL used in links.
 */
@ApplicationScoped
public class PromotionSettings {

    @ConfigProperty(name = "motoria.promotion.fee.featured-7")
    Optional<BigDecimal> featured7Fee;

    @ConfigProperty(name = "motoria.promotion.fee.featured-15")
    Optional<BigDecimal> featured15Fee;

    @ConfigProperty(name = "motoria.promotion.currency", defaultValue = "CRC")
    String currency;

    @ConfigProperty(name = "motoria.promotion.social.networks", defaultValue = "INSTAGRAM,FACEBOOK,TIKTOK")
    Optional<String> networks;

    @ConfigProperty(name = "motoria.promotion.social.hashtags",
            defaultValue = "#Motoria #CarrosCostaRica #AutosUsados #CarrosUsadosCR")
    String hashtags;

    @ConfigProperty(name = "motoria.promotion.portal-base-url", defaultValue = "http://localhost:5173")
    String portalBaseUrl;

    public Optional<BigDecimal> fee(PromotionPlan plan) {
        Optional<BigDecimal> fee = switch (plan) {
            case FEATURED_7 -> featured7Fee;
            case FEATURED_15 -> featured15Fee;
        };
        return fee.filter(value -> value.signum() > 0);
    }

    public String currency() {
        return currency;
    }

    public List<SocialNetwork> networks() {
        return networks.map(value -> Arrays.stream(value.split(","))
                        .map(String::trim)
                        .filter(item -> !item.isEmpty())
                        .map(item -> SocialNetwork.valueOf(item.toUpperCase(Locale.ROOT)))
                        .distinct()
                        .toList())
                .orElse(List.of());
    }

    public String hashtags() {
        return hashtags;
    }

    public String portalBaseUrl() {
        return portalBaseUrl.endsWith("/") ? portalBaseUrl.substring(0, portalBaseUrl.length() - 1) : portalBaseUrl;
    }

    public String listingUrl(UUID listingId) {
        return portalBaseUrl() + "/listings/" + listingId;
    }
}
