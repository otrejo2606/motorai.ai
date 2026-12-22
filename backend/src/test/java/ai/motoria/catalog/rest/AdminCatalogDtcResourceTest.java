package ai.motoria.catalog.rest;

import ai.motoria.catalog.dto.DtcCatalogDtos;
import ai.motoria.catalog.service.CatalogDtcService;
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
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-lectura-obd: the trouble code catalog is read by the backoffice and loaded or edited only by ADMIN. */
@QuarkusTest
class AdminCatalogDtcResourceTest {

    @InjectMock
    CatalogDtcService dtcService;

    @InjectMock
    RedisDataSource redisDataSource;

    @InjectMock
    JsonWebToken jwt;

    private static final String IMPORT = """
            {"rows":[{"protocol":"OBD_II","code":"P0300","description":"Falla","source":"Motoria (demo)"}],
             "replaceSource":"Motoria (demo)"}
            """;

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
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void backofficeReadsButCannotImport() {
        when(dtcService.sources()).thenReturn(List.of("Motoria (demo)"));

        given().when().get("/admin/catalog/dtc-codes/sources").then().statusCode(200).body("[0]", equalTo("Motoria (demo)"));
        given().contentType("application/json").body(IMPORT).when().post("/admin/catalog/dtc-codes/import")
                .then().statusCode(403);
        verify(dtcService, never()).importAll(any());
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void adminImports() {
        when(dtcService.importAll(any())).thenReturn(new DtcCatalogDtos.ImportResult(1, 0, 0));

        given().contentType("application/json").body(IMPORT).when().post("/admin/catalog/dtc-codes/import")
                .then().statusCode(200).body("created", equalTo(1));
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void sellerCannotRead() {
        given().when().get("/admin/catalog/dtc-codes").then().statusCode(403);
    }
}
