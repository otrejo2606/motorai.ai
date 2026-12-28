package ai.motoria.financing.rest;

import ai.motoria.financing.service.CreditComparisonService;
import ai.motoria.financing.service.TransferCostEstimator;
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

import static io.restassured.RestAssured.given;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** add-comparador-credito: the comparison is public; reference rates and the transfer tariff are backoffice. */
@QuarkusTest
class CreditComparisonResourceTest {

    @InjectMock
    CreditComparisonService comparisonService;

    @InjectMock
    TransferCostEstimator transferCostEstimator;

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
        when(comparisonService.referenceRates()).thenReturn(List.of());
        when(transferCostEstimator.versions()).thenReturn(List.of());
    }

    @Test
    void theComparisonIsPublicAndValidatesItsInput() {
        given().contentType("application/json")
                .body("{\"price\":18500000,\"currency\":\"CRC\",\"downPaymentPct\":20,\"termMonths\":72}")
                .when().post("/financing/comparisons").then().statusCode(204);
        // Neither a price nor a listing.
        given().contentType("application/json").body("{\"currency\":\"CRC\",\"termMonths\":72}")
                .when().post("/financing/comparisons").then().statusCode(400);
        given().contentType("application/json")
                .body("{\"price\":18500000,\"currency\":\"EUR\",\"termMonths\":72}")
                .when().post("/financing/comparisons").then().statusCode(400);
        given().contentType("application/json")
                .body("{\"price\":18500000,\"currency\":\"CRC\",\"downPaymentPct\":99,\"termMonths\":72}")
                .when().post("/financing/comparisons").then().statusCode(400);
        given().contentType("application/json")
                .body("{\"price\":18500000,\"currency\":\"CRC\",\"termMonths\":0}")
                .when().post("/financing/comparisons").then().statusCode(400);
    }

    @Test
    void anonymousPeopleDoNotSeeTheBackofficeValues() {
        given().when().get("/admin/financing/reference-rates").then().statusCode(401);
        given().when().get("/admin/financing/transfer-tariffs").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "backoffice", roles = "BACKOFFICE")
    void theBackofficeReadsButDoesNotChangeThem() {
        given().when().get("/admin/financing/reference-rates").then().statusCode(200);
        given().when().get("/admin/financing/transfer-tariffs").then().statusCode(200);
        given().contentType("application/json").body("{\"rate\":4.1,\"asOf\":\"2026-12-20\"}")
                .when().put("/admin/financing/reference-rates/TBP").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "admin", roles = "ADMIN")
    void anAdminUpdatesReferencesAndTariffs() {
        given().contentType("application/json").body("{\"rate\":4.1,\"asOf\":\"2026-12-20\",\"source\":\"BCCR\"}")
                .when().put("/admin/financing/reference-rates/TBP").then().statusCode(204);
        given().contentType("application/json").body("{\"rate\":70,\"asOf\":\"2026-12-20\"}")
                .when().put("/admin/financing/reference-rates/TBP").then().statusCode(400);
        given().contentType("application/json").body("{\"rate\":4.1,\"asOf\":\"2026-12-20\"}")
                .when().put("/admin/financing/reference-rates/LIBOR").then().statusCode(404);
        String tariff = """
                {"validFrom":"2027-01-01","source":"Decreto 41457-JP","minFee":60500,"vatPct":13,
                 "transferTaxPct":2.5,"brackets":[{"upTo":11000000,"pct":2},{"pct":1}]}""";
        given().contentType("application/json").body(tariff)
                .when().post("/admin/financing/transfer-tariffs").then().statusCode(204);
        given().contentType("application/json").body(tariff.replace("\"brackets\":[{\"upTo\":11000000,\"pct\":2},{\"pct\":1}]",
                        "\"brackets\":[]"))
                .when().post("/admin/financing/transfer-tariffs").then().statusCode(400);
    }
}
