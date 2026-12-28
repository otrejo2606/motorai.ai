package ai.motoria.promotion.integration;

import ai.motoria.promotion.domain.SocialNetwork;
import com.fasterxml.jackson.databind.JsonNode;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Instagram and Facebook through the Meta Graph API (add-promocion-redes, design D4).
 * <ul>
 *   <li>Instagram: one container per image ({@code is_carousel_item}), the carousel with the caption, then
 *   {@code media_publish}; a single image is published without carousel.</li>
 *   <li>Facebook page: photos uploaded unpublished, then one feed post with {@code attached_media}.</li>
 * </ul>
 * The URLs are fixed by configuration; the images are Motoria's own public copies.
 */
public class MetaSocialPublisher implements SocialPublisher {

    private static final int STATUS_CHECKS = 10;

    private final HttpForm http;
    private final String graphUrl;
    private final String pageId;
    private final String igUserId;
    private final String accessToken;
    private final long pollMillis;

    public MetaSocialPublisher(HttpClient client, String graphUrl, String pageId, String igUserId, String accessToken,
                               long pollMillis) {
        this.http = new HttpForm(client, accessToken);
        this.graphUrl = trimSlash(Objects.requireNonNull(graphUrl));
        this.pageId = pageId;
        this.igUserId = igUserId;
        this.accessToken = Objects.requireNonNull(accessToken);
        this.pollMillis = pollMillis;
    }

    @Override
    public String name() {
        return "meta";
    }

    @Override
    public Result publish(SocialNetwork network, String caption, List<String> imageUrls) {
        if (imageUrls.isEmpty()) {
            throw new SocialPublishException("The post has no images");
        }
        return switch (network) {
            case INSTAGRAM -> instagram(caption, imageUrls);
            case FACEBOOK -> facebook(caption, imageUrls);
            case TIKTOK -> throw new SocialPublishException("Meta does not publish to TikTok");
        };
    }

    private Result instagram(String caption, List<String> imageUrls) {
        require(igUserId, "Instagram user id");
        String mediaUrl = graphUrl + "/" + igUserId + "/media";
        String containerId;
        List<String> images = imageUrls.subList(0, Math.min(imageUrls.size(), 10));
        if (images.size() == 1) {
            containerId = id(http.postForm(mediaUrl, fields("image_url", images.get(0), "caption", caption)));
        } else {
            List<String> children = new ArrayList<>();
            for (String image : images) {
                children.add(id(http.postForm(mediaUrl, fields("image_url", image, "is_carousel_item", "true"))));
            }
            containerId = id(http.postForm(mediaUrl,
                    fields("media_type", "CAROUSEL", "children", String.join(",", children), "caption", caption)));
        }
        waitUntilFinished(containerId);
        String mediaId = id(http.postForm(graphUrl + "/" + igUserId + "/media_publish", fields("creation_id", containerId)));
        String permalink = http.get(graphUrl + "/" + mediaId + "?fields=permalink&access_token=" + encode(accessToken))
                .path("permalink").asText(null);
        return new Result(mediaId, permalink);
    }

    private Result facebook(String caption, List<String> imageUrls) {
        require(pageId, "Facebook page id");
        Map<String, String> post = fields("message", caption);
        int index = 0;
        for (String image : imageUrls.subList(0, Math.min(imageUrls.size(), 10))) {
            String photoId = id(http.postForm(graphUrl + "/" + pageId + "/photos",
                    fields("url", image, "published", "false")));
            post.put("attached_media[" + index++ + "]", "{\"media_fbid\":\"" + photoId + "\"}");
        }
        String postId = id(http.postForm(graphUrl + "/" + pageId + "/feed", post));
        String permalink = http.get(graphUrl + "/" + postId + "?fields=permalink_url&access_token=" + encode(accessToken))
                .path("permalink_url").asText(null);
        return new Result(postId, permalink);
    }

    /** Instagram processes containers asynchronously; publishing before FINISHED fails. */
    private void waitUntilFinished(String containerId) {
        for (int check = 0; check < STATUS_CHECKS; check++) {
            String status = http.get(graphUrl + "/" + containerId + "?fields=status_code&access_token="
                    + encode(accessToken)).path("status_code").asText("FINISHED");
            if ("FINISHED".equals(status) || "PUBLISHED".equals(status)) {
                return;
            }
            if ("ERROR".equals(status) || "EXPIRED".equals(status)) {
                throw new SocialPublishException("Instagram could not process the images (" + status + ")");
            }
            sleep();
        }
        throw new SocialPublishException("Instagram is still processing the images; try again later");
    }

    private Map<String, String> fields(String... pairs) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (int index = 0; index + 1 < pairs.length; index += 2) {
            fields.put(pairs[index], pairs[index + 1]);
        }
        fields.put("access_token", accessToken);
        return fields;
    }

    private static String id(JsonNode node) {
        String id = node.path("id").asText(null);
        if (id == null || id.isBlank()) {
            throw new SocialPublishException("Meta did not return an id");
        }
        return id;
    }

    private static void require(String value, String what) {
        if (value == null || value.isBlank()) {
            throw new SocialPublishException(what + " is not configured");
        }
    }

    private void sleep() {
        try {
            Thread.sleep(pollMillis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new SocialPublishException("Interrupted", exception);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String trimSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
