package ai.motoria.promotion.rest;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.promotion.dto.PromotionViews;
import ai.motoria.promotion.service.PromotionService;
import ai.motoria.promotion.service.SharePageService;
import ai.motoria.promotion.service.SocialPostService;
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
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyString;

/**
 * add-promocion-redes: prices and link previews are public; buying a placement needs a seller; the social tray is
 * backoffice only.
 */
@QuarkusTest
class PromotionResourcesTest {

    @InjectMock
    PromotionService promotionService;

    @InjectMock
    SocialPostService socialPostService;

    @InjectMock
    SharePageService sharePageService;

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
        when(socialPostService.list(any(), any(), anyInt(), anyInt())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0));
    }

    @Test
    void pricesArePublic() {
        when(promotionService.options()).thenReturn(new PromotionViews.Options(false, "CRC", List.of(), List.of()));
        given().when().get("/promotions/options").then().statusCode(200).body("currency", equalTo("CRC"));
    }

    @Test
    void theLinkPreviewIsPublicHtml() {
        UUID id = UUID.randomUUID();
        when(sharePageService.listingPage(id)).thenReturn(Optional.of("<html>og</html>"));
        given().when().get("/share/listings/" + id).then().statusCode(200)
                .contentType(containsString("text/html"))
                .header("Cache-Control", containsString("max-age"))
                .body(containsString("og"));

        UUID missing = UUID.randomUUID();
        when(sharePageService.listingPage(missing)).thenReturn(Optional.empty());
        when(sharePageService.notFoundPage()).thenReturn("<html>no</html>");
        given().when().get("/share/listings/" + missing).then().statusCode(404);
    }

    @Test
    void buyingAPlacementNeedsASession() {
        given().contentType("application/json").body("{\"plan\":\"FEATURED_7\",\"acceptedFee\":9900}")
                .when().post("/listings/" + UUID.randomUUID() + "/promotions").then().statusCode(401);
        verify(promotionService, never()).create(any(), any());
    }

    @Test
    void anAnonymousUserCannotSeeTheSocialTray() {
        given().when().get("/backoffice/social-posts").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "seller", roles = "SELLER")
    void aSellerCannotSeeTheSocialTray() {
        given().when().get("/backoffice/social-posts").then().statusCode(403);
        given().when().post("/backoffice/social-posts/" + UUID.randomUUID() + "/approve").then().statusCode(403);
        verify(socialPostService, never()).approve(any());
    }

    @Test
    @TestSecurity(user = "staff", roles = "BACKOFFICE")
    void theBackofficeReviewsSocialPosts() {
        given().when().get("/backoffice/social-posts?status=DRAFT&network=TIKTOK").then().statusCode(200)
                .body("total", equalTo(0));
        given().contentType("application/json").body("{\"externalUrl\":\"\"}")
                .when().post("/backoffice/social-posts/" + UUID.randomUUID() + "/mark-published").then().statusCode(400);
    }
}
