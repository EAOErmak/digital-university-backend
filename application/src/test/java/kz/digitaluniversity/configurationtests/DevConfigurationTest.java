package kz.digitaluniversity.configurationtests;

import static org.junit.jupiter.api.Assertions.*;

import kz.digitaluniversity.digital_university.config.DownstreamProperties;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;

@SpringBootTest(
        classes = DevConfigurationTest.PropertiesOnly.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("dev")
class DevConfigurationTest {
    @SpringBootConfiguration
    @EnableConfigurationProperties(DownstreamProperties.class)
    static class PropertiesOnly {}

    @Autowired DownstreamProperties properties;

    @Test
    void devBindsYamlWithoutOpeningASocket() {
        assertEquals("localhost", properties.baseUrl().getHost());
        assertEquals(8090, properties.baseUrl().getPort());
        assertEquals(Duration.ofSeconds(2), properties.timeout());
    }
}
