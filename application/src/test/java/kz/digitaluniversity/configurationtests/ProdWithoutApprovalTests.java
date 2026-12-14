package kz.digitaluniversity.configurationtests;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import kz.digitaluniversity.digital_university.auth.service.JwtService;
import kz.digitaluniversity.digital_university.config.DigitalUniversityApplication;
import kz.digitaluniversity.digital_university.config.DownstreamProperties;
import kz.digitaluniversity.digital_university.course.entity.Course;
import kz.digitaluniversity.digital_university.course.repository.CourseRepository;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentStatus;
import kz.digitaluniversity.digital_university.enrollment.service.EnrollmentService;
import kz.digitaluniversity.digital_university.user.entity.*;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

@SpringBootTest(
        classes = DigitalUniversityApplication.class,
        properties = {
            "CSS_DB_URL=${TEST_DB_URL:jdbc:postgresql://127.0.0.1:5432/digital_university_test}",
            "CSS_DB_USER=${TEST_DB_USERNAME:postgres}",
            "CSS_DB_PASSWORD=${TEST_DB_PASSWORD:postgres}",
            "CSS_JWT_SECRET=test-only-secret-not-for-production-123456789",
            "APP_DOWNSTREAM_BASEURL="
        })
@ActiveProfiles("prod")
@AutoConfigureMockMvc
class ProdWithoutApprovalTests {
    @DynamicPropertySource
    static void accounts(DynamicPropertyRegistry properties) {
        var encoder = new BCryptPasswordEncoder();
        String hash = encoder.encode("test-account-password");
        properties.add("CSS_STUDENT_PASSWORD_HASH", () -> hash);
        properties.add("CSS_TEACHER_PASSWORD_HASH", () -> hash);
    }

    @Autowired MockMvc mvc;
    @Autowired DownstreamProperties properties;
    @Autowired JwtService jwt;
    @Autowired UserDetailsService accounts;
    @Autowired UserRepository users;
    @Autowired CourseRepository courses;
    @Autowired EnrollmentService enrollments;
    @Autowired JdbcTemplate jdbc;

    @Test
    void productionBootsButStartReturns503AndPreservesEnrollment() throws Exception {
        assertNull(properties.baseUrl());
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("status").value("UP"));
        mvc.perform(get("/")).andExpect(status().isOk());
        mvc.perform(
                        post("/api/v1/auth/login")
                                .contentType("application/json")
                                .content(
                                        "{\"username\":\"student\",\"password\":\"test-account-password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("accessToken").isNotEmpty());
        var user =
                users.saveAndFlush(
                        User.builder()
                                .name("Approval test")
                                .email(UUID.randomUUID() + "@example.test")
                                .userType(UserType.STUDENT)
                                .build());
        Course course = null;
        try {
            course =
                    courses.saveAndFlush(
                            Course.builder().name("Approval test").description("Test").build());
            var row = enrollments.register(user.getId(), course.getId());
            UUID id = UUID.fromString(row.id().value());
            String teacher = jwt.issue(accounts.loadUserByUsername("teacher")).accessToken();
            mvc.perform(
                            post("/api/v1/enrollments/" + id + "/start")
                                    .header("Authorization", "Bearer " + teacher)
                                    .header("X-Correlation-Id", "unconfigured-approval"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("code").value("DOWNSTREAM"))
                    .andExpect(jsonPath("message").value("downstream unavailable"))
                    .andExpect(jsonPath("correlationId").value("unconfigured-approval"));
            assertEquals(EnrollmentStatus.ENROLLED, enrollments.get(id).status());
            String student = jwt.issue(accounts.loadUserByUsername("student")).accessToken();
            mvc.perform(
                            get("/api/v1/enrollments/" + id)
                                    .header("Authorization", "Bearer " + student))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("status").value("ENROLLED"));
        } finally {
            jdbc.update("DELETE FROM enrollments WHERE user_id=?", user.getId());
            if (course != null) courses.deleteById(course.getId());
            users.deleteById(user.getId());
        }
    }
}
