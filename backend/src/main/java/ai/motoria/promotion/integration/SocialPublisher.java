package ai.motoria.promotion.integration;

import ai.motoria.promotion.domain.SocialNetwork;

import java.util.List;

/**
 * Publishes an approved post through the API of a network (add-promocion-redes, design D4). Without a publisher for a
 * network, the backoffice publishes by hand ({@code manual}).
 */
public interface SocialPublisher {

    /** {@code meta} or {@code tiktok}. */
    String name();

    /**
     * @param imageUrls public URLs the network downloads, in carousel order
     * @throws SocialPublishException when the network refuses the post; the message never carries credentials
     */
    Result publish(SocialNetwork network, String caption, List<String> imageUrls);

    /**
     * @param externalUrl permalink when the network gives one right away (TikTok processes later: null)
     */
    record Result(String externalId, String externalUrl) {
    }
}
