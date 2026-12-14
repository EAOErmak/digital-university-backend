package kz.digitaluniversity.digital_university.config;

import kz.digitaluniversity.digital_university.enrollment.client.EnrollmentApprovalClient;
import kz.digitaluniversity.digital_university.enrollment.domain.DownstreamUnavailable;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentApproval;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;

@Configuration
public class DownstreamConfig {
    @Bean
    public EnrollmentApproval enrollmentApproval(DownstreamProperties properties) {
        if (properties.baseUrl() == null) {
            return (id, target, actor) -> {
                throw new DownstreamUnavailable();
            };
        }
        return new EnrollmentApprovalClient(approvalClient(properties));
    }

    public RestClient approvalClient(DownstreamProperties properties) {
        var http = HttpClient.newBuilder().connectTimeout(properties.timeout()).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(properties.timeout());
        return RestClient.builder()
                .baseUrl(properties.baseUrl().toString())
                .requestFactory(factory)
                .build();
    }
}
