package ai.motoria.promotion.rest;

import ai.motoria.promotion.service.SeoPageService;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * add-seo-portal: the pages for robots are public, and the page keeps its own content security policy instead of
 * getting a second, stricter one from the global security headers.
 */
@QuarkusTest
class SeoResourceTest {

    @InjectMock
    SeoPageService seoPageService;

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
        when(seoPageService.robots()).thenReturn("User-agent: *\nAllow: /\n");
        when(seoPageService.make(anyString())).thenReturn(new SeoPageService.Page(200, "<h1>Toyota</h1>"));
        when(seoPageService.sitemap()).thenReturn("<?xml version=\"1.0\"?><urlset/>");
    }

    @Test
    void robotsAndSitemapArePublic() {
        given().when().get("/seo/robots.txt").then().statusCode(200).body(containsString("User-agent"));
        given().when().get("/seo/sitemap.xml").then().statusCode(200).contentType(containsString("xml"));
    }

    @Test
    void theLandingPageKeepsItsOwnSecurityPolicy() {
        Response response = given().when().get("/seo/carros/toyota");

        response.then().statusCode(200).body(containsString("<h1>Toyota</h1>"));
        assertEquals(1, response.getHeaders().getValues("Content-Security-Policy").size());
        assertEquals("default-src 'none'; img-src https: http:; style-src 'unsafe-inline'",
                response.getHeader("Content-Security-Policy"));
        assertEquals(1, response.getHeaders().getValues("X-Content-Type-Options").size());
    }

    @Test
    void otherResourcesStillGetTheDefaultPolicy() {
        given().when().get("/seo/robots.txt").then().header("Content-Security-Policy", "default-src 'self'");
    }
}
