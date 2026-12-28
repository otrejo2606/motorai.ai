package ai.motoria.common.audit;

import ai.motoria.common.dto.PageResponse;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.value.ValueCommands;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@QuarkusTest
class AdminAuditLogResourceTest {

    @InjectMock
    AuditLogQuery query;

    @InjectMock
    RedisDataSource redisDataSource;

    @InjectMock
    JsonWebToken jwt;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        ValueCommands<String, Long> values = mock(ValueCommands.class);
        when(redisDataSource.value(Long.class)).thenReturn(values);
        when(values.incr(anyString())).thenReturn(1L);
        when(jwt.getSubject()).thenReturn(null);
    }

    @Test
    @TestSecurity(user = "staff", roles = "BACKOFFICE")
    void backofficeStaffCannotReadTheAuditLog() {
        given().when().get("/admin/audit-log").then().statusCode(403);
    }

    @Test
    void anonymousCannotReadTheAuditLog() {
        given().when().get("/admin/audit-log").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "admin", roles = "ADMIN")
    void adminReadsTheAuditLog() {
        when(query.search(any(), any(), any(), anyInt(), anyInt())).thenReturn(new PageResponse<>(List.of(), 0, 50, 0));
        given().when().get("/admin/audit-log?outcome=FAIL").then().statusCode(200).body("total", equalTo(0));
    }
}
