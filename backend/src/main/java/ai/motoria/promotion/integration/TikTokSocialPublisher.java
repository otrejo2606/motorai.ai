package ai.motoria.promotion.integration;

import ai.motoria.promotion.domain.SocialNetwork;
import com.fasterxml.jackson.databind.JsonNode;

import java.net.http.HttpClient;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * TikTok photo posts through the Content Posting API (add-promocion-redes, design D4): {@code PULL_FROM_URL} with
 * Motoria's public images (the domain must be verified in TikTok) and {@code DIRECT_POST}. TikTok processes the post
 * later, so only the {@code publish_id} is kept.
 */
public class TikTokSocialPublisher implements SocialPublisher {

    private static final int MAX_TITLE = 90;
    private static final int MAX_DESCRIPTION = 4000;

    private final HttpForm http;
    private final String apiUrl;
    private final String accessToken;
    private final String privacyLevel;

    public TikTokSocialPublisher(HttpClient client, String apiUrl, String accessToken, String privacyLevel) {
        this.http = new HttpForm(client, accessToken);
        this.apiUrl = apiUrl.endsWith("/") ? apiUrl.substring(0, apiUrl.length() - 1) : apiUrl;
        this.accessToken = Objects.requireNonNull(accessToken);
        this.privacyLevel = privacyLevel;
    }

    @Override
    public String name() {
        return "tiktok";
    }

    @Override
    public Result publish(SocialNetwork network, String caption, List<String> imageUrls) {
        if (network != SocialNetwork.TIKTOK) {
            throw new SocialPublishException("TikTok publisher only publishes to TikTok");
        }
        if (imageUrls.isEmpty()) {
            throw new SocialPublishException("The post has no images");
        }
        Map<String, Object> postInfo = new LinkedHashMap<>();
        postInfo.put("title", limit(caption.lines().findFirst().orElse("Motoria"), MAX_TITLE));
        postInfo.put("description", limit(caption, MAX_DESCRIPTION));
        postInfo.put("privacy_level", privacyLevel);
        postInfo.put("disable_comment", false);
        postInfo.put("auto_add_music", true);
        Map<String, Object> sourceInfo = new LinkedHashMap<>();
        sourceInfo.put("source", "PULL_FROM_URL");
        sourceInfo.put("photo_cover_index", 0);
        sourceInfo.put("photo_images", imageUrls.subList(0, Math.min(imageUrls.size(), 35)));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("post_info", postInfo);
        body.put("source_info", sourceInfo);
        body.put("post_mode", "DIRECT_POST");
        body.put("media_type", "PHOTO");
        JsonNode response = http.postJson(apiUrl + "/v2/post/publish/content/init/", body, accessToken);
        String code = response.path("error").path("code").asText("ok");
        if (!"ok".equals(code)) {
            throw new SocialPublishException(http.safe("TikTok: " + code + " "
                    + response.path("error").path("message").asText("")));
        }
        String publishId = response.path("data").path("publish_id").asText(null);
        if (publishId == null || publishId.isBlank()) {
            throw new SocialPublishException("TikTok did not return a publish id");
        }
        return new Result(publishId, null);
    }

    private static String limit(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
