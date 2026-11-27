package tn.fst.sms.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * Loads the whole gateway without a config server or Eureka. {@code gateway-test.yml} stands in for the
 * gateway's {@code application.yml} and imports the repository's real {@code config-repo/} files from disk,
 * so the route and CORS property names in them are checked against the actual gateway version.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.config.name=gateway-test",
                "spring.cloud.config.enabled=false",
                "eureka.client.enabled=false",
                "spring.cloud.discovery.enabled=false"
        })
class ApiGatewayApplicationTest {

    // With RANDOM_PORT Spring Boot binds this client to the real HTTP server. (@AutoConfigureWebTestClient would
    // bind it to the application context instead, with a mock request that has no host, which breaks CORS checks.)
    @Autowired
    private WebTestClient client;

    @Test
    void contextLoadsAndHealthIsUp() {
        client.get().uri("/actuator/health").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("UP");
    }

    @Test
    @SuppressWarnings("unchecked")
    void routesFromConfigRepoAreLoaded() {
        List<Map<String, Object>> routes = client.get().uri("/actuator/gateway/routes").exchange()
                .expectStatus().isOk()
                .expectBody(List.class).returnResult().getResponseBody();

        assertThat(routes).extracting(r -> r.get("route_id"))
                .containsExactlyInAnyOrder("student-service", "course-service", "enrollment-service");
        assertThat(routes).extracting(r -> r.get("uri").toString())
                .containsExactlyInAnyOrder("lb://student-service", "lb://course-service", "lb://enrollment-service");
    }

    @Test
    void routeWithoutAnyInstanceAnswers503AndStillCarriesACorrelationId() {
        client.get().uri("/api/students").exchange()
                .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
                .expectHeader().exists("X-Correlation-Id");
    }

    @Test
    void validClientCorrelationIdIsEchoedOnTheResponse() {
        client.get().uri("/api/courses").header("X-Correlation-Id", "demo-42").exchange()
                .expectHeader().valueEquals("X-Correlation-Id", "demo-42");
    }

    @Test
    void corsPreflightFromLocalFrontendIsAllowed() {
        client.options().uri("/api/students")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173");
    }

    @Test
    void corsPreflightFromOtherOriginIsRejected() {
        client.options().uri("/api/students")
                .header(HttpHeaders.ORIGIN, "http://evil.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .exchange()
                .expectStatus().isForbidden();
    }
}
