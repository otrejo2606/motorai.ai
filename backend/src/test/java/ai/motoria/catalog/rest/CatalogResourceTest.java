package ai.motoria.catalog.rest;

import ai.motoria.catalog.dto.CatalogViews;
import ai.motoria.catalog.service.CatalogAdminService;
import ai.motoria.catalog.service.CatalogCsvImportService;
import ai.motoria.catalog.service.CatalogPendingService;
import ai.motoria.catalog.service.CatalogQueryService;
import ai.motoria.catalog.service.CatalogWmiService;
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
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-catalogo-vehiculos (design D7): the dependent lists are public; every write of the catalog and the pending inbox
 * is ADMIN only. Written, not run.
 */
@QuarkusTest
class CatalogResourceTest {

    @InjectMock
    CatalogQueryService queryService;

    @InjectMock
    CatalogWmiService wmiService;

    @InjectMock
    CatalogAdminService adminService;

    @InjectMock
    CatalogCsvImportService importService;

    @InjectMock
    CatalogPendingService pendingService;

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

    private static CatalogViews.MakeView make(String code, String name, List<String> types) {
        return new CatalogViews.MakeView(code, name, null, types, "NHTSA_VPIC", true);
    }

    @Test
    void makesArePublicAndFilteredByVehicleType() {
        when(queryService.activeMakes()).thenReturn(List.of(
                make("TOYOTA", "Toyota", List.of("AUTOMOVIL", "CAMION")),
                make("YAMAHA", "Yamaha", List.of("MOTOCICLETA"))));

        given().when().get("/catalog/makes").then().statusCode(200).body("$", hasSize(2));
        given().when().get("/catalog/makes?vehicleType=motocicleta").then().statusCode(200)
                .body("$", hasSize(1))
                .body("[0].code", equalTo("YAMAHA"));
    }

    @Test
    void versionsArePublicAndKeepTheOnesOfTheYear() {
        when(queryService.activeVersions("TOYOTA.COROLLA")).thenReturn(List.of(
                new CatalogViews.VersionView("TOYOTA.COROLLA.2014.LE", "TOYOTA.COROLLA", "LE", 2014, 2018, null, null,
                        null, null, null, null, "MOTORIA", true),
                new CatalogViews.VersionView("TOYOTA.COROLLA.2020.XEI", "TOYOTA.COROLLA", "XEi", 2020, null, null,
                        null, null, null, null, null, "MOTORIA", true)));

        given().when().get("/catalog/models/TOYOTA.COROLLA/versions?year=2021").then().statusCode(200)
                .body("$", hasSize(1))
                .body("[0].code", equalTo("TOYOTA.COROLLA.2020.XEI"));
    }

    @Test
    void malformedCodesAreRejectedBeforeTheyReachTheCatalog() {
        given().when().get("/catalog/makes/toyota%3Cscript%3E/models").then().statusCode(400);
        given().when().get("/catalog/models/" + "A".repeat(200) + "/versions").then().statusCode(400);
        given().when().get("/catalog/vin/%27%20or%201=1").then().statusCode(400);
        given().when().get("/catalog/models/TOYOTA.COROLLA/versions?year=3000").then().statusCode(400);
        verify(queryService, never()).activeModels(anyString());
        verify(queryService, never()).activeVersions(anyString());
    }

    @Test
    void anonymousCannotWriteTheCatalog() {
        given().contentType("application/json")
                .body("""
                        {"name": "Chery", "vehicleTypes": ["AUTOMOVIL"]}
                        """)
                .when().post("/admin/catalog/makes")
                .then().statusCode(401);
        verify(adminService, never()).createMake(any());
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void aSellerCannotWriteTheCatalogNorReadTheInbox() {
        given().contentType("application/json")
                .body("""
                        {"name": "Chery", "vehicleTypes": ["AUTOMOVIL"]}
                        """)
                .when().post("/admin/catalog/makes")
                .then().statusCode(403);
        given().when().get("/admin/catalog/pending").then().statusCode(403);
        verify(adminService, never()).createMake(any());
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void anAdminCreatesAMake() {
        when(adminService.createMake(any())).thenReturn(make("CHERY", "Chery", List.of("AUTOMOVIL")));

        given().contentType("application/json")
                .body("""
                        {"name": "Chery", "vehicleTypes": ["AUTOMOVIL"]}
                        """)
                .when().post("/admin/catalog/makes")
                .then().statusCode(201)
                .body("code", equalTo("CHERY"));
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void anAdminImportsVersionsAndGetsTheReport() {
        when(importService.importVersions(any())).thenReturn(new CatalogViews.ImportReport(true, 2, 1, 0,
                List.of(new CatalogViews.ImportError(3, "year_from", "INVALID", "a year between 1900 and 2100"))));

        given().contentType("application/json")
                .body("""
                        {"csv": "model_code,name", "dryRun": true}
                        """)
                .when().post("/admin/catalog/versions/import")
                .then().statusCode(200)
                .body("created", equalTo(1))
                .body("errors[0].line", equalTo(3));
    }
}
