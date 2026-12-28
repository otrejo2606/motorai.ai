package ai.motoria.promotion.integration;

import ai.motoria.promotion.domain.SocialNetwork;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * add-promocion-redes D4: the Meta and TikTok publishers against a fake API. The token never ends up in an error.
 */
class SocialPublishersHttpTest {

    private static final String TOKEN = "secret-token-123";

    private HttpServer server;
    private String base;
    private final List<String> calls = new CopyOnWriteArrayList<>();
    private final Map<String, Function<String, String>> routes = new ConcurrentHashMap<>();
    private final Map<String, Integer> statuses = new ConcurrentHashMap<>();
    private final Map<String, String> headers = new ConcurrentHashMap<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String path = exchange.getRequestURI().getPath();
            String query = exchange.getRequestURI().getRawQuery();
            calls.add(exchange.getRequestMethod() + " " + path + " " + URLDecoder.decode(body, StandardCharsets.UTF_8)
                    + (query == null ? "" : " ?" + query));
            String auth = exchange.getRequestHeaders().getFirst("Authorization");
            if (auth != null) {
                headers.put(path, auth);
            }
            Function<String, String> route = routes.getOrDefault(exchange.getRequestMethod() + " " + path,
                    ignored -> "{\"error\":{\"message\":\"no route\"}}");
            byte[] response = route.apply(body).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(statuses.getOrDefault(path, 200), response.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(response);
            }
        });
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private MetaSocialPublisher meta() {
        return new MetaSocialPublisher(HttpClient.newHttpClient(), base + "/v21.0/", "page1", "ig1", TOKEN, 1);
    }

    @Test
    void instagramPublishesACarousel() {
        int[] counter = {0};
        routes.put("POST /v21.0/ig1/media", body -> "{\"id\":\"c" + counter[0]++ + "\"}");
        routes.put("GET /v21.0/c2", body -> "{\"status_code\":\"FINISHED\"}");
        routes.put("POST /v21.0/ig1/media_publish", body -> "{\"id\":\"m9\"}");
        routes.put("GET /v21.0/m9", body -> "{\"permalink\":\"https://www.instagram.com/p/m9\"}");

        SocialPublisher.Result result = meta().publish(SocialNetwork.INSTAGRAM, "Hola ₡",
                List.of("https://cdn/1.jpg", "https://cdn/2.jpg"));

        assertEquals("m9", result.externalId());
        assertEquals("https://www.instagram.com/p/m9", result.externalUrl());
        assertTrue(calls.get(0).contains("image_url=https://cdn/1.jpg") && calls.get(0).contains("is_carousel_item=true"));
        assertTrue(calls.get(2).contains("media_type=CAROUSEL") && calls.get(2).contains("children=c0,c1")
                && calls.get(2).contains("caption=Hola ₡"));
        assertTrue(calls.stream().anyMatch(call -> call.contains("creation_id=c2")));
    }

    @Test
    void facebookAttachesUnpublishedPhotosToOnePost() {
        int[] counter = {0};
        routes.put("POST /v21.0/page1/photos", body -> "{\"id\":\"p" + counter[0]++ + "\"}");
        routes.put("POST /v21.0/page1/feed", body -> "{\"id\":\"page1_77\"}");
        routes.put("GET /v21.0/page1_77", body -> "{\"permalink_url\":\"https://www.facebook.com/77\"}");

        SocialPublisher.Result result = meta().publish(SocialNetwork.FACEBOOK, "Texto",
                List.of("https://cdn/1.jpg", "https://cdn/2.jpg"));

        assertEquals("page1_77", result.externalId());
        assertEquals("https://www.facebook.com/77", result.externalUrl());
        assertTrue(calls.get(0).contains("published=false"));
        String feed = calls.stream().filter(call -> call.contains("/feed")).findFirst().orElseThrow();
        assertTrue(feed.contains("attached_media[0]={\"media_fbid\":\"p0\"}"));
        assertTrue(feed.contains("attached_media[1]={\"media_fbid\":\"p1\"}"));
    }

    @Test
    void anErrorOfMetaNeverCarriesTheToken() {
        statuses.put("/v21.0/page1/photos", 400);
        routes.put("POST /v21.0/page1/photos", body -> "{\"error\":{\"message\":\"Invalid token " + TOKEN + "\"}}");

        SocialPublishException exception = assertThrows(SocialPublishException.class,
                () -> meta().publish(SocialNetwork.FACEBOOK, "Texto", List.of("https://cdn/1.jpg")));

        assertTrue(exception.getMessage().startsWith("HTTP 400"));
        assertFalse(exception.getMessage().contains(TOKEN));
    }

    @Test
    void tiktokPullsThePhotosFromMotoria() {
        routes.put("POST /v2/post/publish/content/init/",
                body -> "{\"data\":{\"publish_id\":\"p_pub_1\"},\"error\":{\"code\":\"ok\",\"message\":\"\"}}");
        TikTokSocialPublisher publisher = new TikTokSocialPublisher(HttpClient.newHttpClient(), base, TOKEN,
                "SELF_ONLY");

        SocialPublisher.Result result = publisher.publish(SocialNetwork.TIKTOK, "Toyota Corolla\nmás texto",
                List.of("https://cdn/1.jpg"));

        assertEquals("p_pub_1", result.externalId());
        assertNull(result.externalUrl());
        assertEquals("Bearer " + TOKEN, headers.get("/v2/post/publish/content/init/"));
        String call = calls.get(0);
        assertTrue(call.contains("\"source\":\"PULL_FROM_URL\"") && call.contains("\"media_type\":\"PHOTO\""));
        assertTrue(call.contains("\"title\":\"Toyota Corolla\"") && call.contains("\"privacy_level\":\"SELF_ONLY\""));
    }

    @Test
    void tiktokRefusalIsReported() {
        routes.put("POST /v2/post/publish/content/init/",
                body -> "{\"data\":{},\"error\":{\"code\":\"url_ownership_unverified\",\"message\":\"verify\"}}");
        TikTokSocialPublisher publisher = new TikTokSocialPublisher(HttpClient.newHttpClient(), base, TOKEN,
                "PUBLIC_TO_EVERYONE");

        SocialPublishException exception = assertThrows(SocialPublishException.class,
                () -> publisher.publish(SocialNetwork.TIKTOK, "x", List.of("https://cdn/1.jpg")));
        assertTrue(exception.getMessage().contains("url_ownership_unverified"));
        assertThrows(SocialPublishException.class,
                () -> publisher.publish(SocialNetwork.INSTAGRAM, "x", List.of("https://cdn/1.jpg")));
    }
}
