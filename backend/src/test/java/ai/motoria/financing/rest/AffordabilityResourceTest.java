package ai.motoria.financing.rest;

import ai.motoria.financing.service.AffordabilityService;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-que-carro-me-alcanza: «¿Qué carro me alcanza?» is public, like the comparison, and validates its input. The
 * bodies are text blocks (no escapes in the strings).
 */
@QuarkusTest
class AffordabilityResourceTest {

    @InjectMock
    AffordabilityService affordabilityService;

    @InjectMock
    RedisDataSource redisDataSource;

    @InjectMock
    JsonWebToken jwt;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        ValueCommands<String, Long> valueCommands = mock(ValueCommands.class);
        KeyCommands<String> keyCommands = mock(KeyCommands.class);
        when(redisDataSource.value(Long.class)).thenReturn(valueCommands);
        when(redisDataSource.key()).thenReturn(keyCommands);
        when(valueCommands.incr(anyString())).thenReturn(1L);
        when(jwt.getSubject()).thenReturn(null);
    }

    private static void post(String body, int status) {
        given().contentType("application/json").body(body)
                .when().post("/financing/affordability").then().statusCode(status);
    }

    @Test
    void itIsPublicAndValidatesItsInput() {
        post("""
                {"currency":"CRC","downPayment":3000000,"termMonths":72,"monthlyPayment":250000}""", 204);
        // Without an installment it is still valid: the profile gives it, or nothing is computed.
        post("""
                {"currency":"CRC","downPayment":0,"termMonths":72}""", 204);
        verify(affordabilityService, times(2)).affordability(any());

        post("""
                {"currency":"EUR","downPayment":3000000,"termMonths":72,"monthlyPayment":250000}""", 400);
        post("""
                {"currency":"CRC","termMonths":72,"monthlyPayment":250000}""", 400);
        post("""
                {"currency":"CRC","downPayment":-1,"termMonths":72,"monthlyPayment":250000}""", 400);
        post("""
                {"currency":"CRC","downPayment":3000000,"termMonths":121,"monthlyPayment":250000}""", 400);
        post("""
                {"currency":"CRC","downPayment":3000000,"termMonths":72,"monthlyPayment":0}""", 400);
    }
}
