package kz.digitaluniversity.digital_university.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import kz.digitaluniversity.digital_university.auth.controller.AuthController;
import kz.digitaluniversity.digital_university.auth.service.*;
import kz.digitaluniversity.digital_university.config.*;
import kz.digitaluniversity.digital_university.enrollment.domain.*;
import kz.digitaluniversity.digital_university.enrollment.handler.EnrollmentController;
import kz.digitaluniversity.digital_university.enrollment.service.EnrollmentService;
import kz.digitaluniversity.digital_university.handler.*;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.util.*;

@WebMvcTest(
        controllers = {AuthController.class, EnrollmentController.class},
        properties = {
            "security.jwt.secret=test-only-secret-not-for-production-123456789",
            "app.dev.student-password=test-student-password",
            "app.dev.teacher-password=test-teacher-password"
        })
@ContextConfiguration(classes = DigitalUniversityApplication.class)
@Import({
    SecurityConfig.class,
    DevUsers.class,
    AuthService.class,
    JwtService.class,
    ApiExceptionHandler.class,
    CorrelationFilter.class
})
@ActiveProfiles("dev")
class AuthSecurityTests {
    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @Autowired JwtDecoder decoder;
    @Autowired org.springframework.security.oauth2.jwt.JwtEncoder encoder;
    @Autowired UserDetailsService users;
    @MockitoBean EnrollmentService service;
    final UUID id = UUID.randomUUID();

    EnrollmentView view(EnrollmentStatus status) {
        return new EnrollmentView(new EnrollmentId(id.toString()), "1:2", 1L, 2L, status);
    }

    String json(Object body) throws Exception {
        return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(body);
    }

    String bearer(String user) {
        return "Bearer " + jwt.issue(users.loadUserByUsername(user)).accessToken();
    }

    @Test
    void loginIssuesHs256WithSubjectRolesAndFifteenMinuteExpiration() throws Exception {
        var response =
                mvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType("application/json")
                                        .content(
                                                json(
                                                        Map.of(
                                                                "username",
                                                                "student",
                                                                "password",
                                                                "test-student-password"))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("tokenType").value("Bearer"))
                        .andExpect(jsonPath("expiresIn").value(900))
                        .andReturn();
        String token =
                com.jayway.jsonpath.JsonPath.read(
                        response.getResponse().getContentAsString(), "$.accessToken");
        var decoded = decoder.decode(token);
        assertEquals("student", decoded.getSubject());
        assertEquals(List.of("STUDENT"), decoded.getClaimAsStringList("roles"));
        assertEquals("HS256", decoded.getHeaders().get("alg"));
        assertEquals(
                900, Duration.between(decoded.getIssuedAt(), decoded.getExpiresAt()).toSeconds());
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("username").value("student"))
                .andExpect(jsonPath("authorities[0]").value("ROLE_STUDENT"));
    }

    @Test
    void unknownUserAndWrongPasswordHaveSameError() throws Exception {
        for (String user : List.of("student", "unknown"))
            mvc.perform(
                            post("/api/v1/auth/login")
                                    .header("X-Correlation-Id", "login-1")
                                    .contentType("application/json")
                                    .content(json(Map.of("username", user, "password", "bad"))))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("code").value("UNAUTHENTICATED"))
                    .andExpect(jsonPath("message").value("bad username or password"))
                    .andExpect(jsonPath("correlationId").value("login-1"));
    }

    @Test
    void createReadValidationNotFoundAndDuplicateKeepTheirHttpContract() throws Exception {
        when(service.register(1L, 2L)).thenReturn(view(EnrollmentStatus.ENROLLED));
        mvc.perform(
                        post("/api/v1/enrollments")
                                .header("Authorization", bearer("student"))
                                .contentType("application/json")
                                .content(json(Map.of("userId", 1, "courseId", 2))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/enrollments/" + id))
                .andExpect(jsonPath("status").value("ENROLLED"));
        when(service.get(id)).thenReturn(view(EnrollmentStatus.ENROLLED));
        mvc.perform(get("/api/v1/enrollments/" + id).header("Authorization", bearer("student")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("id").value(id.toString()));
        mvc.perform(
                        post("/api/v1/enrollments")
                                .header("Authorization", bearer("student"))
                                .header("X-Correlation-Id", "validation-1")
                                .contentType("application/json")
                                .content(json(Map.of("courseId", 2))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("code").value("VALIDATION"))
                .andExpect(jsonPath("message", org.hamcrest.Matchers.containsString("userId")))
                .andExpect(jsonPath("correlationId").value("validation-1"));
        when(service.get(id)).thenThrow(new EnrollmentNotFound());
        mvc.perform(get("/api/v1/enrollments/" + id).header("Authorization", bearer("student")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("code").value("NOT_FOUND"));
        when(service.register(1L, 2L)).thenThrow(new DuplicateEnrollment());
        mvc.perform(
                        post("/api/v1/enrollments")
                                .header("Authorization", bearer("student"))
                                .contentType("application/json")
                                .content(json(Map.of("userId", 1, "courseId", 2))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("code").value("DUPLICATE"));
    }

    @Test
    void missingOrBadJwtIs401AndJuniorNeverReachesLockedService() throws Exception {
        mvc.perform(get("/api/v1/enrollments/" + id).header("X-Correlation-Id", "missing-1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("message").value("valid token required"))
                .andExpect(jsonPath("correlationId").value("missing-1"));
        mvc.perform(get("/api/v1/enrollments/" + id).header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        mvc.perform(
                        post("/api/v1/enrollments/" + id + "/start")
                                .header("Authorization", bearer("student"))
                                .header("X-Correlation-Id", "denied-1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("code").value("FORBIDDEN"))
                .andExpect(jsonPath("message").value("not allowed for your role"))
                .andExpect(jsonPath("correlationId").value("denied-1"));
        verifyNoInteractions(service);
    }

    @Test
    void seniorUsesAuthenticationNameAndDownstreamErrorsAreMapped() throws Exception {
        when(service.start(id, "teacher")).thenReturn(view(EnrollmentStatus.STUDYING));
        mvc.perform(
                        post("/api/v1/enrollments/" + id + "/start")
                                .header("Authorization", bearer("teacher")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("status").value("STUDYING"));
        when(service.start(id, "teacher")).thenThrow(new DownstreamUnavailable());
        mvc.perform(
                        post("/api/v1/enrollments/" + id + "/start")
                                .header("Authorization", bearer("teacher")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("code").value("DOWNSTREAM"));
        doThrow(new DownstreamRejected()).when(service).start(id, "teacher");
        mvc.perform(
                        post("/api/v1/enrollments/" + id + "/start")
                                .header("Authorization", bearer("teacher")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("code").value("DOWNSTREAM_REJECTED"));
    }

    @Test
    void unmappedBugsDoNotExposeExceptionDetails() throws Exception {
        when(service.get(id)).thenThrow(new RuntimeException("private database detail"));
        mvc.perform(get("/api/v1/enrollments/" + id).header("Authorization", bearer("student")))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("code").value("INTERNAL"))
                .andExpect(jsonPath("message").value("internal error"))
                .andExpect(jsonPath("trace").doesNotExist());
    }

    @Test
    void expiredTamperedAndWrongIssuerTokensAreRejected() throws Exception {
        var valid = jwt.issue(users.loadUserByUsername("student")).accessToken();
        String[] parts = valid.split("\\.");
        String tampered =
                parts[0]
                        + "."
                        + parts[1]
                        + "."
                        + (parts[2].startsWith("A") ? "B" : "A")
                        + parts[2].substring(1);
        var now = java.time.Instant.now();
        var expiredClaims =
                org.springframework.security.oauth2.jwt.JwtClaimsSet.builder()
                        .issuer(JwtService.ISSUER)
                        .subject("student")
                        .issuedAt(now.minusSeconds(1800))
                        .expiresAt(now.minusSeconds(900))
                        .claim("roles", List.of("STUDENT"))
                        .build();
        var issuerClaims =
                org.springframework.security.oauth2.jwt.JwtClaimsSet.builder()
                        .issuer("other-product")
                        .subject("student")
                        .issuedAt(now)
                        .expiresAt(now.plusSeconds(900))
                        .claim("roles", List.of("STUDENT"))
                        .build();
        var header =
                org.springframework.security.oauth2.jwt.JwsHeader.with(
                                org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256)
                        .build();
        String expired =
                encoder.encode(
                                org.springframework.security.oauth2.jwt.JwtEncoderParameters.from(
                                        header, expiredClaims))
                        .getTokenValue();
        String otherIssuer =
                encoder.encode(
                                org.springframework.security.oauth2.jwt.JwtEncoderParameters.from(
                                        header, issuerClaims))
                        .getTokenValue();
        for (String token : List.of(tampered, expired, otherIssuer)) {
            mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("message").value("valid token required"));
        }
        verifyNoInteractions(service);
    }
}
