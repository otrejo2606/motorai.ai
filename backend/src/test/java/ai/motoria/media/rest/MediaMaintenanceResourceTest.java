package ai.motoria.media.rest;

import ai.motoria.media.service.ServicePhotoSanitizer;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Security audit S2: the re-encoding of the quote-request photos already stored is an ADMIN-only maintenance call.
 */
@QuarkusTest
class MediaMaintenanceResourceTest {

    @InjectMock
    ServicePhotoSanitizer servicePhotoSanitizer;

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
    void anonymousCallIsRejected() {
        given().when().post("/backoffice/media/service-photos/sanitize").then().statusCode(401);
        verify(servicePhotoSanitizer, never()).sanitizePending(anyInt());
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void backofficeWithoutAdminIsRejected() {
        given().when().post("/backoffice/media/service-photos/sanitize").then().statusCode(403);
        verify(servicePhotoSanitizer, never()).sanitizePending(anyInt());
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void adminRunsABatch() {
        when(servicePhotoSanitizer.sanitizePending(20)).thenReturn(new ServicePhotoSanitizer.Result(3, 0, 0));

        given().when().post("/backoffice/media/service-photos/sanitize?limit=20")
                .then().statusCode(200).body("sanitized", equalTo(3)).body("remaining", equalTo(0));
    }
}
