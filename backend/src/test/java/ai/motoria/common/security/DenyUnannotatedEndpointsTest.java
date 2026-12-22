package ai.motoria.common.security;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;

/** B9: an endpoint without a security annotation is denied (quarkus.security.jaxrs.deny-unannotated-endpoints). */
@QuarkusTest
class DenyUnannotatedEndpointsTest {

    /** Test-only endpoint that forgot its annotation. */
    @Path("/test-probe/unannotated")
    public static class ProbeResource {
        @GET
        public String probe() {
            return "open";
        }
    }

    @Test
    void anonymousCallersAreDenied() {
        given().when().get("/test-probe/unannotated").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void evenAnAdminIsDenied() {
        given().when().get("/test-probe/unannotated").then().statusCode(403);
    }
}
