package ai.motoria.catalog.rest;

import ai.motoria.catalog.dto.CatalogViews;
import ai.motoria.catalog.service.CatalogMakeLogoService;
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

/** add-logos-marcas: only an ADMIN uploads, removes, shows or withdraws a make logo. */
@QuarkusTest
class AdminCatalogLogoResourceTest {

    @InjectMock
    CatalogMakeLogoService logoService;

    @InjectMock
    RedisDataSource redisDataSource;

    @InjectMock
    JsonWebToken jwt;

    private static final String UPLOAD = "{\"fileName\":\"logo.svg\",\"contentBase64\":\"PHN2Zy8+\"}";

    @BeforeEach
    void setUp() {
        ValueCommands<String, Long> valueCommands = mock(ValueCommands.class);
        KeyCommands<String> keyCommands = mock(KeyCommands.class);
        when(redisDataSource.value(Long.class)).thenReturn(valueCommands);
        when(redisDataSource.key()).thenReturn(keyCommands);
        when(valueCommands.incr(anyString())).thenReturn(1L);
        when(jwt.getSubject()).thenReturn(null);
    }

    private static CatalogViews.MakeView view(String url, Boolean enabled) {
        return new CatalogViews.MakeView("TOYOTA", "Toyota", null, List.of("AUTOMOVIL"), "NHTSA_VPIC", true, url,
                url == null ? null : "SVG", enabled);
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void adminUploadsRemovesAndSwitches() {
        when(logoService.upload(anyString(), any())).thenReturn(view("https://media.test/catalog/logos/toyota-1.svg", true));
        when(logoService.setEnabled(anyString(), any())).thenReturn(view("https://media.test/catalog/logos/toyota-1.svg", false));
        when(logoService.remove(anyString())).thenReturn(view(null, false));

        given().contentType("application/json").body(UPLOAD).when().put("/admin/catalog/makes/TOYOTA/logo")
                .then().statusCode(200).body("logoType", equalTo("SVG")).body("logoEnabled", equalTo(true));
        given().contentType("application/json").body("{\"enabled\":false}").when()
                .put("/admin/catalog/makes/TOYOTA/logo/enabled").then().statusCode(200).body("logoEnabled", equalTo(false));
        given().when().delete("/admin/catalog/makes/TOYOTA/logo").then().statusCode(200);
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void badCodeOrEmptyBodyIsRejected() {
        given().contentType("application/json").body(UPLOAD).when().put("/admin/catalog/makes/toyota<script>/logo")
                .then().statusCode(400);
        given().contentType("application/json").body("{\"contentBase64\":\"\"}").when()
                .put("/admin/catalog/makes/TOYOTA/logo").then().statusCode(400);
        verify(logoService, never()).upload(anyString(), any());
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void backofficeCannotTouchLogos() {
        given().contentType("application/json").body(UPLOAD).when().put("/admin/catalog/makes/TOYOTA/logo")
                .then().statusCode(403);
        given().contentType("application/json").body("{\"enabled\":false}").when()
                .put("/admin/catalog/makes/TOYOTA/logo/enabled").then().statusCode(403);
        given().when().delete("/admin/catalog/makes/TOYOTA/logo").then().statusCode(403);
        verify(logoService, never()).upload(anyString(), any());
        verify(logoService, never()).remove(anyString());
    }

    @Test
    void anonymousCannotUpload() {
        given().contentType("application/json").body(UPLOAD).when().put("/admin/catalog/makes/TOYOTA/logo")
                .then().statusCode(401);
    }
}
