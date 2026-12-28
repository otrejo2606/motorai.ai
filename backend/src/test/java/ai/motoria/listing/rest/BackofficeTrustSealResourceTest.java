package ai.motoria.listing.rest;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.listing.domain.TrustSeal;
import ai.motoria.listing.domain.TrustSealStatus;
import ai.motoria.listing.domain.TrustSealSuspensionReason;
import ai.motoria.listing.dto.SuspendedTrustSealResponse;
import ai.motoria.listing.exception.ListingInvalidStateException;
import ai.motoria.listing.service.ListingService;
import ai.motoria.listing.service.TrustSealService;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.restassured.http.ContentType;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-sello-trust-verified D7: the professional review queue and the backoffice actions on a suspended seal. */
@QuarkusTest
class BackofficeTrustSealResourceTest {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");
    private static final TrustSeal.Review DONE = new TrustSeal.Review(NOW, NOW.plusSeconds(86_400), true);

    @InjectMock
    TrustSealService trustSealService;

    @InjectMock
    ListingService listingService;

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

    private static TrustSeal suspended() {
        return new TrustSeal(TrustSealStatus.SUSPENDED, null, DONE, DONE, DONE, List.of("NEW_DAMAGE_REPORTED"), List.of(),
                List.of(TrustSealSuspensionReason.NEW_DAMAGE), NOW);
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void theAnalystSeesTheQueue() {
        UUID listingId = UUID.randomUUID();
        when(trustSealService.suspended(anyInt(), anyInt())).thenReturn(new PageResponse<>(List.of(
                new SuspendedTrustSealResponse(listingId, "MOT-2587", "Toyota RAV4", "Toyota", "RAV4", 2020,
                        ListingStatus.PUBLISHED, NOW, List.of(TrustSealSuspensionReason.VIN_MISMATCH),
                        List.of("ALERT_VIN_MISMATCH"), null, null)), 0, 20, 1));

        given().when().get("/backoffice/listings/trust-seals/suspended")
                .then().statusCode(200)
                .body("total", equalTo(1))
                .body("items[0].publicCode", equalTo("MOT-2587"))
                .body("items[0].suspensionReasons[0]", equalTo("VIN_MISMATCH"));
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void reportingADamageSuspendsTheSeal() {
        UUID listingId = UUID.randomUUID();
        when(trustSealService.reportDamage(eq(listingId), anyString())).thenReturn(suspended());

        given().contentType(ContentType.JSON).body("{\"note\":\"Golpe en la puerta trasera\"}")
                .when().post("/backoffice/listings/" + listingId + "/trust-seal/damage-report")
                .then().statusCode(200)
                .body("status", equalTo("SUSPENDED"))
                .body("suspensionReasons[0]", equalTo("NEW_DAMAGE"))
                .body("criticalReasons[0]", equalTo("NEW_DAMAGE_REPORTED"));
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void liftingNeedsANote() {
        UUID listingId = UUID.randomUUID();

        given().contentType(ContentType.JSON).body("{\"note\":\" \"}")
                .when().post("/backoffice/listings/" + listingId + "/trust-seal/lift")
                .then().statusCode(400);
        verify(trustSealService, never()).lift(any(), any());
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void liftingASealThatIsNotSuspendedIsAConflict() {
        UUID listingId = UUID.randomUUID();
        when(trustSealService.lift(eq(listingId), anyString()))
                .thenThrow(new ListingInvalidStateException("The trust seal of the listing is not suspended"));

        given().contentType(ContentType.JSON).body("{\"note\":\"Revisado\"}")
                .when().post("/backoffice/listings/" + listingId + "/trust-seal/lift")
                .then().statusCode(409);
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "USER")
    void aSellerCannotLiftASuspension() {
        given().contentType(ContentType.JSON).body("{\"note\":\"Todo bien\"}")
                .when().post("/backoffice/listings/" + UUID.randomUUID() + "/trust-seal/lift")
                .then().statusCode(403);
        verify(trustSealService, never()).lift(any(), any());
    }
}
