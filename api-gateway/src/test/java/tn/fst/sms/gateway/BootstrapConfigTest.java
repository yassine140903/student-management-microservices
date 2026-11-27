package tn.fst.sms.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/** The gateway's own application.yml must stay a bootstrap file: its name and the config-server import, nothing else. */
class BootstrapConfigTest {

    @Test
    void applicationYmlOnlyHoldsNameAndConfigImport() throws IOException {
        List<PropertySource<?>> sources =
                new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"));
        assertThat(sources).hasSize(1);
        EnumerablePropertySource<?> source = (EnumerablePropertySource<?>) sources.get(0);

        assertThat(source.getPropertyNames()).containsExactlyInAnyOrder("spring.application.name", "spring.config.import");
        assertThat(source.getProperty("spring.application.name")).isEqualTo("api-gateway");
        assertThat(source.getProperty("spring.config.import"))
                .isEqualTo("configserver:${CONFIG_SERVER_URL:http://localhost:8888}");
    }
}
