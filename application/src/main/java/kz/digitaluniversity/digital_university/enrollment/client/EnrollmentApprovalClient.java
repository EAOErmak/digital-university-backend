package kz.digitaluniversity.digital_university.enrollment.client;

import kz.digitaluniversity.digital_university.enrollment.domain.*;

import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class EnrollmentApprovalClient implements EnrollmentApproval {
    private final RestClient client;

    public EnrollmentApprovalClient(RestClient client) {
        this.client = client;
    }

    public void approve(EnrollmentId id, EnrollmentStatus target, String actor) {
        try {
            client.post()
                    .uri("/enrollment-approvals")
                    .header("X-Correlation-Id", MDC.get("correlationId"))
                    .body(new ApprovalRequest(id.value(), target.name(), actor))
                    .retrieve()
                    .toBodilessEntity();
        } catch (ResourceAccessException ex) {
            throw new DownstreamUnavailable();
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 429 || ex.getStatusCode().is5xxServerError())
                throw new DownstreamUnavailable();
            if (ex.getStatusCode().is4xxClientError()) throw new DownstreamRejected();
            throw ex;
        }
    }

    private record ApprovalRequest(String enrollmentId, String status, String actor) {}
}
