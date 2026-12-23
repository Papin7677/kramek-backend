package cz.kramek;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;

// Public so integration tests in module packages (cz.kramek.catalog, ...) can import it.
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer("postgres:18");   // same version as docker-compose.yml
    }

    @Bean
    @Primary
    RecordingMailer recordingMailer() {
        return new RecordingMailer();
    }

    /** Stands in for GoPay, so no test can ever reach the real one, whatever .env says. */
    @Bean(initMethod = "start", destroyMethod = "stop")
    WireMockServer gopayStub() {
        return new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    }

    @Bean
    DynamicPropertyRegistrar gopayProperties(WireMockServer gopayStub) {
        return registry -> {
            registry.add("kramek.gopay.base-url", () -> gopayStub.baseUrl() + "/api");
            registry.add("kramek.gopay.read-timeout", () -> "1s");
            registry.add("kramek.rate-limit.per-minute", () -> "100000");      // every test shares one address
            registry.add("kramek.packeta.mode", () -> "mock");
            registry.add("kramek.feed.file", () -> "target/feed-test/heureka.xml");
        };
    }

}
