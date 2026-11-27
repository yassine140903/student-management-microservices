package tn.fst.sms.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Starts the real config server on the {@code native} profile against the repository's actual
 * {@code config-repo/} folder (the working directory of a Maven test run is the module folder).
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.profiles.active=native",
                "spring.cloud.config.server.native.search-locations=file:../config-repo/",
                "eureka.client.enabled=false"
        })
class ConfigServerNativeTest {

    @Autowired
    private TestRestTemplate rest;

    @SuppressWarnings("unchecked")
    private Map<String, Object> mergedProperties(String application) {
        ResponseEntity<Map> response = rest.getForEntity("/" + application + "/default", Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<Map<String, Object>> sources = (List<Map<String, Object>>) response.getBody().get("propertySources");
        assertThat(sources).as("property sources for " + application).isNotEmpty();
        return sources.stream()
                .flatMap(s -> ((Map<String, Object>) s.get("source")).entrySet().stream())
                // the most specific property source comes first, so keep the first value seen
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (first, second) -> first));
    }

    @Test
    void servesGatewayConfigWithTheThreeRoutes() {
        Map<String, Object> props = mergedProperties("api-gateway");

        assertThat(props)
                .containsEntry("spring.cloud.gateway.server.webflux.routes[0].id", "student-service")
                .containsEntry("spring.cloud.gateway.server.webflux.routes[1].id", "course-service")
                .containsEntry("spring.cloud.gateway.server.webflux.routes[2].id", "enrollment-service");
    }

    @Test
    void servesSharedEurekaDefaultsToEveryClient() {
        // Any application name gets config-repo/application.yml.
        Map<String, Object> props = mergedProperties("some-other-service");

        assertThat(props.get("eureka.client.service-url.defaultZone"))
                .isEqualTo("${EUREKA_URL:http://localhost:8761/eureka/}");
    }

    @Test
    void gatewaySpecificFileOverridesSharedActuatorExposure() {
        Map<String, Object> props = mergedProperties("api-gateway");

        assertThat(props.get("management.endpoints.web.exposure.include")).isEqualTo("health,info,refresh,gateway");
        assertThat(mergedProperties("some-other-service").get("management.endpoints.web.exposure.include"))
                .isEqualTo("health,info,refresh");
    }

    @Test
    void healthIsUpOnNativeProfile() {
        ResponseEntity<Map> response = rest.getForEntity("/actuator/health", Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).containsEntry("status", "UP");
    }
}
