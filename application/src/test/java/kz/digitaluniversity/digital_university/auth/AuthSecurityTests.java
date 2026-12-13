package kz.digitaluniversity.digital_university.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import kz.digitaluniversity.digital_university.auth.controller.AuthController;
import kz.digitaluniversity.digital_university.auth.service.*;
import kz.digitaluniversity.digital_university.config.*;
import kz.digitaluniversity.digital_university.course.controller.CourseController;
import kz.digitaluniversity.digital_university.course.entity.Course;
import kz.digitaluniversity.digital_university.course.service.CourseService;
import kz.digitaluniversity.digital_university.enrollment.domain.*;
import kz.digitaluniversity.digital_university.enrollment.handler.EnrollmentController;
import kz.digitaluniversity.digital_university.enrollment.service.EnrollmentService;
import kz.digitaluniversity.digital_university.handler.*;
import kz.digitaluniversity.digital_university.user.controller.UserController;
import kz.digitaluniversity.digital_university.user.entity.User;
import kz.digitaluniversity.digital_university.user.entity.UserType;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;
import kz.digitaluniversity.digital_university.user.service.UserService;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.util.*;

@WebMvcTest(
        controllers = {
            AuthController.class,
            CourseController.class,
            EnrollmentController.class,
            UserController.class
        },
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
    @Autowired @Qualifier("jwtDecoder") JwtDecoder decoder;
    @Autowired org.springframework.security.oauth2.jwt.JwtEncoder encoder;
    @Autowired UserDetailsService users;
    @Autowired PasswordEncoder passwords;
    @MockitoBean EnrollmentService service;
    @MockitoBean CourseService courseService;
    @MockitoBean UserService userService;
    @MockitoBean UserRepository userRepository;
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
    void currentProfileIncludesDisplayNameRoleAndReferenceUserId() throws Exception {
        when(userRepository.findByEmailIgnoreCase("student"))
                .thenReturn(
                        Optional.of(
                                User.builder()
                                        .id(42L)
                                        .email("student")
                                        .name("Student Nickname")
                                        .userType(UserType.STUDENT)
                                        .build()));

        mvc.perform(get("/api/me").header("Authorization", bearer("student")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("userId").value(42))
                .andExpect(jsonPath("username").value("student"))
                .andExpect(jsonPath("name").value("Student Nickname"))
                .andExpect(jsonPath("email").value("student"))
                .andExpect(jsonPath("authorities[0]").value("ROLE_STUDENT"));
    }

    @Test
    void studentsCanReadCourseCatalogAndTeachersCanReadUsers() throws Exception {
        when(courseService.getListCourses())
                .thenReturn(
                        List.of(
                                Course.builder()
                                        .id(7L)
                                        .name("Java")
                                        .description("Java fundamentals")
                                        .build()));
        when(userService.getListUser())
                .thenReturn(
                        List.of(
                                User.builder()
                                        .id(42L)
                                        .email("student@example.test")
                                        .name("Student")
                                        .userType(UserType.STUDENT)
                                        .build()));

        mvc.perform(get("/api/v1/courses").header("Authorization", bearer("student")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(7))
                .andExpect(jsonPath("$[0].name").value("Java"));
        mvc.perform(get("/api/v1/users").header("Authorization", bearer("teacher")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("student@example.test"))
                .andExpect(jsonPath("$[0].userType").value("STUDENT"));
    }

    @Test
    void onlyTeachersCanCreateAndUpdateCourses() throws Exception {
        when(courseService.createCourse("Java", "Java fundamentals"))
                .thenReturn(
                        Course.builder()
                                .id(8L)
                                .name("Java")
                                .description("Java fundamentals")
                                .build());
        when(courseService.updateCourse(8L, "Java II", "Advanced Java"))
                .thenReturn(
                        Course.builder()
                                .id(8L)
                                .name("Java II")
                                .description("Advanced Java")
                                .build());

        mvc.perform(
                        post("/api/v1/courses")
                                .header("Authorization", bearer("student"))
                                .contentType("application/json")
                                .content(
                                        json(
                                                Map.of(
                                                        "name",
                                                        "Java",
                                                        "description",
                                                        "Java fundamentals"))))
                .andExpect(status().isForbidden());
        mvc.perform(
                        post("/api/v1/courses")
                                .header("Authorization", bearer("teacher"))
                                .contentType("application/json")
                                .content(
                                        json(
                                                Map.of(
                                                        "name",
                                                        "Java",
                                                        "description",
                                                        "Java fundamentals"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("id").value(8))
                .andExpect(jsonPath("name").value("Java"));
        mvc.perform(
                        patch("/api/v1/courses/8")
                                .header("Authorization", bearer("teacher"))
                                .contentType("application/json")
                                .content(
                                        json(
                                                Map.of(
                                                        "name",
                                                        "Java II",
                                                        "description",
                                                        "Advanced Java"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("name").value("Java II"));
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
    void registrationCreatesStudentWithNormalizedEmailAndBcryptPassword() throws Exception {
        when(userRepository.existsByEmailIgnoreCase("new@example.test")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class)))
                .thenAnswer(
                        invocation -> {
                            User user = invocation.getArgument(0);
                            user.setId(42L);
                            return user;
                        });

        var response =
                mvc.perform(
                                post("/auth/register")
                                        .header("Authorization", "Bearer stale-invalid-token")
                                        .contentType("application/json")
                                        .content(
                                                json(
                                                        Map.of(
                                                                "name",
                                                                "New Student",
                                                                "email",
                                                                "NEW@Example.Test",
                                                                "password",
                                                                "secret-password",
                                                                "userType",
                                                                "TEACHER"))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("tokenType").value("Bearer"))
                        .andExpect(jsonPath("expiresIn").value(900))
                        .andReturn();

        var captor = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(captor.capture());
        User saved = captor.getValue();
        assertEquals("new@example.test", saved.getEmail());
        assertEquals(UserType.STUDENT, saved.getUserType());
        assertNotEquals("secret-password", saved.getPasswordHash());
        assertTrue(passwords.matches("secret-password", saved.getPasswordHash()));

        String token =
                com.jayway.jsonpath.JsonPath.read(
                        response.getResponse().getContentAsString(), "$.accessToken");
        var decoded = decoder.decode(token);
        assertEquals("new@example.test", decoded.getSubject());
        assertEquals(List.of("STUDENT"), decoded.getClaimAsStringList("roles"));
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("authorities[0]").value("ROLE_STUDENT"));
    }

    @Test
    void registrationRejectsDuplicateEmail() throws Exception {
        when(userRepository.existsByEmailIgnoreCase("taken@example.test")).thenReturn(true);
        mvc.perform(
                        post("/api/v1/auth/register")
                                .header("Authorization", "Bearer stale-invalid-token")
                                .contentType("application/json")
                                .content(
                                        json(
                                                Map.of(
                                                        "name",
                                                        "Already Taken",
                                                        "email",
                                                        "taken@example.test",
                                                        "password",
                                                        "secret-password"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("code").value("DUPLICATE_EMAIL"));
        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void loginAcceptsRegisteredEmailAsUsernameOrEmailField() throws Exception {
        User account =
                User.builder()
                        .id(44L)
                        .email("person@example.test")
                        .name("Person")
                        .passwordHash(passwords.encode("secret-password"))
                        .userType(UserType.TEACHER)
                        .build();
        when(userRepository.findByEmailIgnoreCase("person@example.test"))
                .thenReturn(Optional.of(account));

        var response =
                mvc.perform(
                        post("/api/v1/auth/login")
                                .contentType("application/json")
                                .content(
                                        json(
                                                Map.of(
                                                        "email",
                                                        "person@example.test",
                                                        "password",
                                                        "secret-password"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("accessToken").isNotEmpty())
                .andReturn();
        String token =
                com.jayway.jsonpath.JsonPath.read(
                        response.getResponse().getContentAsString(), "$.accessToken");
        assertEquals(List.of("TEACHER"), decoder.decode(token).getClaimAsStringList("roles"));
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("authorities[0]").value("ROLE_TEACHER"));
    }

    @Test
    void configuredFrontendCanSendCorsPreflightRequests() throws Exception {
        for (String path : List.of("/api/v1/auth/register", "/auth/register"))
            mvc.perform(
                            options(path)
                                    .header("Origin", "http://localhost:5173")
                                    .header("Access-Control-Request-Method", "POST"))
                    .andExpect(status().isOk())
                    .andExpect(
                            header()
                                    .string(
                                            "Access-Control-Allow-Origin",
                                            "http://localhost:5173"));
        mvc.perform(
                        options("/api/v1/courses/1")
                                .header("Origin", "http://localhost:5173")
                                .header("Access-Control-Request-Method", "PATCH"))
                .andExpect(status().isOk())
                .andExpect(
                        header()
                                .string(
                                        "Access-Control-Allow-Origin",
                                        "http://localhost:5173"));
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
