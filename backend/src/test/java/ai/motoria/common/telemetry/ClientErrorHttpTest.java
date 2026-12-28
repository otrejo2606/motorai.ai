package ai.motoria.common.telemetry;

import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@QuarkusTest
class ClientErrorHttpTest {

    static final String ID = "3f2b8c1e-1111-4222-8333-444455556666";

    @InjectMock
    RedisDataSource redisDataSource;

    ValueCommands<String, Long> counters;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        counters = mock(ValueCommands.class);
        when(redisDataSource.value(Long.class)).thenReturn(counters);
        when(counters.incr(anyString())).thenReturn(1L);
    }

    static Map<String, Object> report(String message) {
        return Map.of("app", "portal-cliente", "release", "1.4.2", "correlationId", ID, "reportId", ID,
                "kind", "render", "name", "Error", "message", message, "path", "/vehiculos/:id",
                "futureField", "ignored");
    }

    @Test
    void anonymousReportIsAccepted() {
        given().contentType("application/json").body(report("pantalla rota"))
                .when().post("/client-errors")
                .then().statusCode(204);
    }

    @Test
    void oversizedFieldIsRejected() {
        given().contentType("application/json").body(report("x".repeat(501)))
                .when().post("/client-errors")
                .then().statusCode(400);
    }

    @Test
    void bodyLargerThan64KbAnswers413() {
        given().contentType("application/json").body(new byte[70 * 1024])
                .when().post("/client-errors")
                .then().statusCode(413).body("code", equalTo("MEDIA_TOO_LARGE"));
    }

    @Test
    void pastTheDailyQuotaOfTheClientAddressAnswers429() {
        when(counters.incr(startsWith("quota:client-error-reports:"))).thenReturn(201L);
        given().contentType("application/json").body(report("pantalla rota"))
                .when().post("/client-errors")
                .then().statusCode(429).body("code", equalTo("DAILY_QUOTA_EXCEEDED"));
    }
}
