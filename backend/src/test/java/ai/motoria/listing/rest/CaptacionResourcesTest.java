package ai.motoria.listing.rest;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.listing.dto.ListingImportViews;
import ai.motoria.listing.dto.ListingLifecycleViews;
import ai.motoria.listing.service.AvailabilityTokens;
import ai.motoria.listing.service.FavoriteService;
import ai.motoria.listing.service.ListingAvailabilityService;
import ai.motoria.listing.service.ListingImportService;
import ai.motoria.listing.service.SavedSearchService;
import ai.motoria.notification.dto.NotificationViews;
import ai.motoria.notification.service.NotificationInbox;
import ai.motoria.promotion.service.PromotionGrants;
import ai.motoria.promotion.service.SocialPostService;
import ai.motoria.user.dto.ReferralViews;
import ai.motoria.user.service.ReferralService;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-captacion-mercado: who may call the new endpoints, and that body-less POSTs are accepted. */
@QuarkusTest
class CaptacionResourcesTest {

    @InjectMock
    ListingAvailabilityService availabilityService;

    @InjectMock
    FavoriteService favoriteService;

    @InjectMock
    SavedSearchService savedSearchService;

    @InjectMock
    ListingImportService importService;

    @InjectMock
    NotificationInbox notificationInbox;

    @InjectMock
    PromotionGrants promotionGrants;

    @InjectMock
    SocialPostService socialPostService;

    @InjectMock
    ReferralService referralService;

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
    }

    @Test
    void theOneClickLinkIsPublicAndTheGetChangesNothing() {
        UUID listing = UUID.randomUUID();
        ListingLifecycleViews.AvailabilityLink link = new ListingLifecycleViews.AvailabilityLink(listing, "Corolla",
                BigDecimal.TEN, "CRC", ListingStatus.PUBLISHED, AvailabilityTokens.Action.CONFIRM, Instant.now());
        when(availabilityService.describe("tok")).thenReturn(link);
        when(availabilityService.apply(eq("tok"), any())).thenReturn(link);

        given().when().get("/listing-availability/tok").then().statusCode(200).body("action", equalTo("CONFIRM"));
        verify(availabilityService, never()).apply(anyString(), any());

        given().when().post("/listing-availability/tok").then().statusCode(200);
        verify(availabilityService).apply(eq("tok"), isNull());
    }

    @Test
    @TestSecurity(user = "seller", roles = "SELLER")
    void bodyLessLifecyclePostsAreAccepted() {
        UUID listing = UUID.randomUUID();
        given().when().post("/listings/" + listing + "/availability/confirm").then().statusCode(204);
        given().when().post("/listings/" + listing + "/reactivate").then().statusCode(204);
        given().when().post("/listings/" + listing + "/sold").then().statusCode(204);
        given().contentType("application/json").body("{\"soldVia\":\"MOTORIA\"}")
                .when().post("/listings/" + listing + "/sold").then().statusCode(204);
        verify(availabilityService).markSold(listing, ai.motoria.listing.domain.SoldVia.MOTORIA);
        given().contentType("application/json").body("{\"price\":0}")
                .when().put("/listings/" + listing + "/price").then().statusCode(400);
    }

    @Test
    void personalListsNeedASession() {
        given().when().get("/me/favorites/ids").then().statusCode(401);
        given().when().get("/me/saved-searches").then().statusCode(401);
        given().when().get("/me/notifications/unread-count").then().statusCode(401);
        given().when().get("/me/referral").then().statusCode(401);
        given().when().get("/me/promotion-credits").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "buyer", roles = "BUYER")
    void aSignedInPersonUsesTheirLists() {
        when(favoriteService.ids()).thenReturn(List.of());
        when(notificationInbox.unreadCount()).thenReturn(new NotificationViews.UnreadCount(3));
        when(notificationInbox.list(anyBoolean(), anyInt(), anyInt())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0));
        when(referralService.mine()).thenReturn(new ReferralViews.Referral("ABCDEFGH", "http://x/?ref=ABCDEFGH", 0, 0, 5));
        UUID listing = UUID.randomUUID();
        given().when().put("/me/favorites/" + listing).then().statusCode(204);
        verify(favoriteService).add(listing);
        given().when().get("/me/favorites/ids").then().statusCode(200);
        given().when().get("/me/notifications/unread-count").then().statusCode(200).body("count", equalTo(3));
        given().when().get("/me/notifications").then().statusCode(200);
        given().when().post("/me/notifications/read-all").then().statusCode(204);
        given().when().get("/me/referral").then().statusCode(200).body("code", equalTo("ABCDEFGH"));
        given().contentType("application/json").body("{\"name\":\"\",\"params\":{}}")
                .when().post("/me/saved-searches").then().statusCode(400);
    }

    @Test
    @TestSecurity(user = "seller", roles = "SELLER")
    void onlyDealersUploadACsv() {
        given().contentType("text/csv").body("placa,precio\n").when().post("/dealer/listings/import")
                .then().statusCode(403);
        when(importService.parseText(anyString())).thenReturn(new ListingImportViews.ParsedListing(null, null, null,
                null, null, null, null, null, null, null, null, null, List.of("BRAND_NOT_FOUND")));
        given().contentType("application/json").body("{\"text\":\"hola\"}").when().post("/listings/import/parse")
                .then().statusCode(200).body("warnings[0]", equalTo("BRAND_NOT_FOUND"));
    }

    @Test
    @TestSecurity(user = "dealer", roles = "DEALER")
    void aDealerUploadsACsv() {
        when(importService.importCsv(anyString())).thenReturn(new ListingImportViews.ImportReport(0, 0, 0, List.of()));
        given().contentType("text/csv").body("placa,precio,km,provincia,transmision\n").when()
                .post("/dealer/listings/import").then().statusCode(200).body("total", equalTo(0));
    }

    @Test
    @TestSecurity(user = "seller", roles = "SELLER")
    void roundupsAreForTheBackoffice() {
        given().contentType("application/json").body("{\"theme\":\"NEW_THIS_WEEK\",\"network\":\"INSTAGRAM\"}")
                .when().post("/backoffice/social-posts/roundups").then().statusCode(403);
        verify(socialPostService, never()).createRoundup(any(), any());
    }
}
