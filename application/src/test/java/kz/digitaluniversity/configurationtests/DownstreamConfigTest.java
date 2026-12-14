package kz.digitaluniversity.configurationtests;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import kz.digitaluniversity.digital_university.config.DownstreamConfig;
import kz.digitaluniversity.digital_university.config.DownstreamProperties;
import kz.digitaluniversity.digital_university.enrollment.client.EnrollmentApprovalClient;
import kz.digitaluniversity.digital_university.enrollment.domain.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

class DownstreamConfigTest {
    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(DownstreamProperties.class)
    @Import(DownstreamConfig.class)
    static class ApprovalConfiguration {}

    private final ApplicationContextRunner context =
            new ApplicationContextRunner()
                    .withUserConfiguration(ApprovalConfiguration.class)
                    .withPropertyValues("app.downstream.timeout=2s");

    @Test
    void missingUrlBindsAndBlocksApproval() {
        context.withPropertyValues("app.downstream.base-url=${UNCONFIGURED_APPROVAL_URL:}")
                .run(
                        ctx -> {
                            assertThat(ctx).hasNotFailed().hasSingleBean(EnrollmentApproval.class);
                            assertThat(ctx.getBean(DownstreamProperties.class).baseUrl()).isNull();
                            assertThrows(
                                    DownstreamUnavailable.class,
                                    () ->
                                            ctx.getBean(EnrollmentApproval.class)
                                                    .approve(
                                                            new EnrollmentId("test"),
                                                            EnrollmentStatus.STUDYING,
                                                            "teacher"));
                        });
    }

    @Test
    void configuredUrlSelectsRealHttpAdapter() {
        context.withPropertyValues("app.downstream.base-url=https://approval.example.test")
                .run(
                        ctx -> {
                            assertThat(ctx).hasNotFailed().hasSingleBean(EnrollmentApproval.class);
                            assertThat(ctx.getBean(EnrollmentApproval.class))
                                    .isInstanceOf(EnrollmentApprovalClient.class);
                        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"/relative", "ftp://approval.example.test", "localhost:8090"})
    void invalidConfiguredUrlStillFailsStartup(String url) {
        context.withPropertyValues("app.downstream.base-url=" + url)
                .run(ctx -> assertThat(ctx).hasFailed());
    }
}
