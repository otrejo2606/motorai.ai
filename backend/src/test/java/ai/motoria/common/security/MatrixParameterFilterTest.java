package ai.motoria.common.security;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Security audit S1: {@code /backoffice;x/...} reached the backoffice endpoints while the IP list of the proxy only
 * matched {@code /backoffice/...}. A path with a matrix parameter never reaches a resource.
 */
@QuarkusTest
class MatrixParameterFilterTest {

    @Test
    void pathWithMatrixParameterIsRejectedBeforeRouting() {
        given().urlEncodingEnabled(false).when().get("/backoffice;x/services/bookings")
                .then().statusCode(400).body("code", equalTo(MatrixParameterFilter.CODE));
        given().urlEncodingEnabled(false).when().get("/backoffice/services;a=b/bookings")
                .then().statusCode(400);
        given().urlEncodingEnabled(false).when().get("/admin;/users")
                .then().statusCode(400);
        given().urlEncodingEnabled(false).when().post("/listings/00000000-0000-0000-0000-000000000000;x/publish")
                .then().statusCode(400);
    }

    @Test
    void encodedSemicolonIsRejectedToo() {
        given().urlEncodingEnabled(false).when().get("/backoffice%3Bx/services/bookings").then().statusCode(400);
        given().urlEncodingEnabled(false).when().get("/backoffice%3bx/services/bookings").then().statusCode(400);
    }

    @Test
    void internalQuarkusPathsAreCoveredAsWell() {
        given().urlEncodingEnabled(false).when().get("/q;x/health").then().statusCode(400);
    }

    @Test
    void plainPathsAndSemicolonsInTheQueryStringAreNotAffected() {
        // Without the matrix parameter the same path reaches authentication (401), not the filter.
        given().when().get("/backoffice/services/bookings").then().statusCode(401);
        given().urlEncodingEnabled(false).when().get("/backoffice/services/bookings?q=a;b").then().statusCode(401);
    }

    @Test
    void detection() {
        assertTrue(MatrixParameterFilter.hasMatrixParameter("/backoffice;x/a"));
        assertTrue(MatrixParameterFilter.hasMatrixParameter("/a/b;"));
        assertTrue(MatrixParameterFilter.hasMatrixParameter("/a%3Bx/b"));
        assertFalse(MatrixParameterFilter.hasMatrixParameter("/backoffice/services/bookings"));
        assertFalse(MatrixParameterFilter.hasMatrixParameter(null));
    }
}
