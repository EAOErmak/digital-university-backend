package kz.digitaluniversity.digital_university.auth;

import com.jayway.jsonpath.JsonPath;
import kz.digitaluniversity.digital_university.auth.controller.AuthController;
import kz.digitaluniversity.digital_university.auth.service.*;
import kz.digitaluniversity.digital_university.config.*;
import kz.digitaluniversity.digital_university.course.controller.CourseController;
import kz.digitaluniversity.digital_university.course.service.CourseService;
import kz.digitaluniversity.digital_university.enrollment.controller.EnrollmentController;
import kz.digitaluniversity.digital_university.enrollment.service.EnrollmentService;
import kz.digitaluniversity.digital_university.user.controller.UserController;
import kz.digitaluniversity.digital_university.user.entity.*;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;
import kz.digitaluniversity.digital_university.user.service.UserService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {AuthController.class, UserController.class,
        CourseController.class, EnrollmentController.class}, properties = {
        "spring.config.import=",
        "security.jwt.secret=test-only-secret-not-for-production-123456789",
        "security.jwt.expiration-seconds=7200"})
@Import({SecurityConfig.class, WebConfig.class, AuthService.class, JwtService.class})
class AuthSecurityTests {
    @Autowired MockMvc mvc;
    @Autowired PasswordEncoder passwords;
    @Autowired JwtService jwt;
    @Autowired JwtEncoder encoder;
    @Autowired JwtDecoder decoder;
    @MockitoBean UserRepository users;
    @MockitoBean UserService userService;
    @MockitoBean CourseService courses;
    @MockitoBean EnrollmentService enrollments;
    private final Map<String, User> accounts = new HashMap<>();

    @BeforeEach
    void repository() {
        when(users.existsByEmailIgnoreCase(anyString())).thenAnswer(call -> accounts.containsKey(call.getArgument(0)));
        when(users.findByEmailIgnoreCase(anyString())).thenAnswer(call -> Optional.ofNullable(accounts.get(call.getArgument(0))));
        when(users.saveAndFlush(any(User.class))).thenAnswer(call -> {
            User user = call.getArgument(0);
            user.setId((long) accounts.size() + 1);
            accounts.put(user.getEmail(), user);
            return user;
        });
    }

    private String register(String extra) throws Exception {
        String response = mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Dana\",\"email\":\"Dana@example.test\",\"password\":\"password123\"" + extra + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("tokenType").value("Bearer"))
                .andExpect(jsonPath("expiresIn").value(7200))
                .andExpect(jsonPath("userId").value(1))
                .andExpect(jsonPath("passwordHash").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.accessToken");
    }

    private String teacherToken() {
        return jwt.issue(User.builder().id(99L).userType(UserType.TEACHER).build()).accessToken();
    }

    @Test
    void registrationHashesPasswordIgnoresRequestedRoleAndIssuesUsableJwt() throws Exception {
        String token = register(",\"userType\":\"TEACHER\"");
        var decoded = decoder.decode(token);
        assertEquals(7200, java.time.Duration.between(decoded.getIssuedAt(), decoded.getExpiresAt()).getSeconds());
        User user = accounts.get("dana@example.test");
        assertEquals(UserType.STUDENT, user.getUserType());
        assertNotEquals("password123", user.getPasswordHash());
        assertTrue(passwords.matches("password123", user.getPasswordHash()));
        mvc.perform(get("/course/all").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mvc.perform(post("/course").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verify(courses, never()).createCourse(any(), any());
    }

    @Test
    void loginAcceptsNormalizedEmailAndRejectsWrongPassword() throws Exception {
        register("");
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"DANA@example.test\",\"password\":\"password123\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("accessToken").isString());
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"dana@example.test\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"missing@example.test\",\"password\":\"password123\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void duplicateEmailAndConcurrentDuplicateReturnConflict() throws Exception {
        register("");
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Other\",\"email\":\"DANA@example.test\",\"password\":\"password123\"}"))
                .andExpect(status().isConflict());
        when(users.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(users.saveAndFlush(any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException("duplicate"));
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Other\",\"email\":\"dana@example.test\",\"password\":\"password123\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidRegistrationReturnsBadRequest() throws Exception {
        for (String body : List.of("{}",
                "{\"name\":\"Dana\",\"email\":\"invalid\",\"password\":\"password123\"}",
                "{\"name\":\"Dana\",\"email\":\"dana@example.test\",\"password\":\"short\"}",
                "{\"name\":\"Dana\",\"email\":\"dana@example.test\",\"password\":\"" + "я".repeat(40) + "\"}")) {
            mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void missingMalformedTamperedAndExpiredTokensAreRejected() throws Exception {
        mvc.perform(get("/course/all")).andExpect(status().isUnauthorized());
        String valid = register("");
        String[] parts = valid.split("\\.");
        String signature = (parts[2].startsWith("A") ? "B" : "A") + parts[2].substring(1);
        Instant now = Instant.now();
        String expired = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer(JwtService.ISSUER).subject("1")
                        .issuedAt(now.minusSeconds(7200)).expiresAt(now.minusSeconds(3600))
                        .claim("role", "STUDENT").build())).getTokenValue();
        for (String token : List.of("invalid", parts[0] + "." + parts[1] + "." + signature, expired)) {
            mvc.perform(get("/course/all").header("Authorization", "Bearer " + token))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void studentCanOnlyReadOwnProfileAndEnrollmentsAndEnrollAsSelf() throws Exception {
        String token = register("");
        when(userService.getUserById(1L)).thenReturn(accounts.get("dana@example.test"));
        mvc.perform(get("/user/1").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("passwordHash").doesNotExist());
        mvc.perform(get("/enrollment/user/1").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mvc.perform(post("/enrollment").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"user_id\":1,\"course_id\":10}"))
                .andExpect(status().isOk());
        mvc.perform(post("/enrollment").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"user_id\":2,\"course_id\":10}"))
                .andExpect(status().isForbidden());
        for (String url : List.of("/user/2", "/user/all", "/enrollment/user/2", "/enrollment/course/10")) {
            mvc.perform(get(url).header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
        }
        mvc.perform(patch("/enrollment/1/status").param("status", "STUDYING")
                .header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
        mvc.perform(post("/user").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verify(userService, never()).getUserById(2L);
        verify(enrollments, never()).createEnrollment(2L, 10L);
        verify(enrollments, never()).changeStatus(any(), any());
    }

    @Test
    void teacherCanCreateCoursesAndManageEnrollments() throws Exception {
        String token = teacherToken();
        mvc.perform(post("/course").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Java\",\"description\":\"Basics\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/user/all").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mvc.perform(get("/user/2").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mvc.perform(get("/enrollment/course/10").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mvc.perform(patch("/enrollment/1/status").param("status", "STUDYING")
                .header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        verify(courses).createCourse("Java", "Basics");
        verify(enrollments).changeStatus(eq(1L), any());
    }

    @Test
    void legacyAccountWithoutPasswordCannotLogIn() throws Exception {
        accounts.put("legacy@example.test", User.builder().id(7L).email("legacy@example.test").build());
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"legacy@example.test\",\"password\":\"password123\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void corsAllowsFrontendAuthorizationAndPatch() throws Exception {
        mvc.perform(options("/enrollment/1/status").header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "PATCH")
                .header("Access-Control-Request-Headers", "authorization,content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }
}
