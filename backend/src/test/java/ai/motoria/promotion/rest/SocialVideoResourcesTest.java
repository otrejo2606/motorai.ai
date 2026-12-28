package ai.motoria.promotion.rest;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.promotion.service.SocialVideoService;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-videos-redes: the videos are a backoffice tool; the worker endpoints answer only to the worker secret.
 */
@QuarkusTest
class SocialVideoResourcesTest {

    private static final String TOKEN = "test-worker-secret-0123456789abcdef-xyz";

    @InjectMock
    SocialVideoService service;

    @InjectMock
    RedisDataSource redisDataSource;

    @InjectMock
    JsonWebToken jwt;

    @BeforeEach
    void setUp() {
        ValueCommands<String, Long> valueCommands = mock(ValueCommands.class);
        KeyCommands<String> keyCommands = mock(KeyCommands.class);
        when(redisDataSource.value(Long.class)).thenReturn(valueCommands);
        when(redisDataSource.key()).thenReturn(keyCommands);
        when(valueCommands.incr(anyString())).thenReturn(1L);
        when(jwt.getSubject()).thenReturn(null);
        when(service.list(any(), anyInt(), anyInt())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0));
        when(service.claim()).thenReturn(Optional.empty());
    }

    @Test
    void anonymousCannotSeeTheVideos() {
        given().when().get("/backoffice/social-videos").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "seller", roles = "SELLER")
    void sellersCannotSeeTheVideos() {
        given().when().get("/backoffice/social-videos").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "staff", roles = "BACKOFFICE")
    void staffListsTheVideos() {
        given().when().get("/backoffice/social-videos").then().statusCode(200);
    }

    @Test
    @TestSecurity(user = "staff", roles = "BACKOFFICE")
    void staffUploadsARecording() {
        UUID id = UUID.randomUUID();
        given().contentType("audio/webm").body(new byte[2048])
                .when().put("/backoffice/social-videos/" + id + "/scenes/0/recording").then().statusCode(204);
        verify(service).record(eq(id), eq(0), startsWith("audio/webm"), any());
    }

    @Test
    void workerNeedsItsToken() {
        given().when().post("/internal/social-videos/claim").then().statusCode(403);
        given().header("X-Motoria-Worker-Token", "wrong-token-wrong-token-wrong-token-x")
                .when().post("/internal/social-videos/claim").then().statusCode(403);
        verify(service, never()).claim();
        given().header("X-Motoria-Worker-Token", TOKEN)
                .when().post("/internal/social-videos/claim").then().statusCode(204);
    }

    @Test
    @TestSecurity(user = "staff", roles = "BACKOFFICE")
    void aPersonCannotActAsTheWorker() {
        given().when().post("/internal/social-videos/claim").then().statusCode(403);
        given().when().get("/internal/social-videos/" + UUID.randomUUID() + "/scenes/1/photo").then().statusCode(403);
    }
}
