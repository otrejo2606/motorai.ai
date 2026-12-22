package ai.motoria.common.config;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;

/** Metrics live on the management interface (port 9000 in production), never on the public port. */
@QuarkusTest
class ManagementInterfaceTest {

    @Test
    void metricsAreNotServedOnThePublicPort() {
        given().when().get("/q/metrics").then().statusCode(404);
    }
}
