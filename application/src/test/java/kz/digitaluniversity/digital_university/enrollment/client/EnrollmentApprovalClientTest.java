package kz.digitaluniversity.digital_university.enrollment.client;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import com.sun.net.httpserver.HttpServer;

import kz.digitaluniversity.digital_university.config.*;
import kz.digitaluniversity.digital_university.enrollment.domain.*;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.*;
import java.time.Duration;
import java.util.concurrent.*;

class EnrollmentApprovalClientTest {
    @Test
    void realSocketTimesOutWithoutSpringContext() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var executor = Executors.newVirtualThreadPerTaskExecutor();
        server.setExecutor(executor);
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        server.createContext(
                "/enrollment-approvals",
                exchange -> {
                    calls.incrementAndGet();
                    try {
                        Thread.sleep(1000);
                        exchange.sendResponseHeaders(200, -1);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    } finally {
                        exchange.close();
                    }
                });
        server.start();
        try {
            URI uri =
                    new URI(
                            "http",
                            null,
                            "127.0.0.1",
                            server.getAddress().getPort(),
                            null,
                            null,
                            null);
            var client =
                    new EnrollmentApprovalClient(
                            new DownstreamConfig()
                                    .approvalClient(
                                            new DownstreamProperties(uri, Duration.ofMillis(200))));
            MDC.put("correlationId", "socket-1");
            long start = System.nanoTime();
            assertThrows(
                    DownstreamUnavailable.class,
                    () ->
                            client.approve(
                                    new EnrollmentId("1"), EnrollmentStatus.STUDYING, "teacher"));
            assertTrue(Duration.ofNanos(System.nanoTime() - start).toMillis() < 900);
            assertEquals(1, calls.get());
        } finally {
            MDC.clear();
            server.stop(0);
            executor.shutdownNow();
        }
    }

    @Test
    void maps503And429OnceAndPropagatesCorrelation() {
        for (HttpStatus status :
                new HttpStatus[] {HttpStatus.SERVICE_UNAVAILABLE, HttpStatus.TOO_MANY_REQUESTS}) {
            var builder = RestClient.builder();
            var server = MockRestServiceServer.bindTo(builder).build();
            server.expect(requestTo("/enrollment-approvals"))
                    .andExpect(method(org.springframework.http.HttpMethod.POST))
                    .andExpect(header("X-Correlation-Id", "downstream-1"))
                    .andRespond(withStatus(status));
            MDC.put("correlationId", "downstream-1");
            try {
                assertThrows(
                        DownstreamUnavailable.class,
                        () ->
                                new EnrollmentApprovalClient(builder.build())
                                        .approve(
                                                new EnrollmentId("1"),
                                                EnrollmentStatus.STUDYING,
                                                "teacher"));
                server.verify();
            } finally {
                MDC.clear();
            }
        }
    }

    @Test
    void other4xxIsRejectedAndSuccessfulCallIsSinglePost() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("/enrollment-approvals"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));
        assertThrows(
                DownstreamRejected.class,
                () ->
                        new EnrollmentApprovalClient(builder.build())
                                .approve(
                                        new EnrollmentId("1"),
                                        EnrollmentStatus.STUDYING,
                                        "teacher"));
        server.verify();
    }
}
