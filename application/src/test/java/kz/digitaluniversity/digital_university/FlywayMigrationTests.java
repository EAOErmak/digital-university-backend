package kz.digitaluniversity.digital_university;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import kz.digitaluniversity.digital_university.course.entity.Course;
import kz.digitaluniversity.digital_university.course.repository.CourseRepository;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentStatus;
import kz.digitaluniversity.digital_university.enrollment.persistence.Enrollment;
import kz.digitaluniversity.digital_university.enrollment.persistence.EnrollmentRepository;
import kz.digitaluniversity.digital_university.user.entity.User;
import kz.digitaluniversity.digital_university.user.entity.UserType;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

@SpringBootTest(
        classes = kz.digitaluniversity.digital_university.config.DigitalUniversityApplication.class,
        properties = "spring.config.import=")
@ActiveProfiles({"dev", "test"})
class FlywayMigrationTests {

    @Autowired private Flyway flyway;

    @Autowired private JdbcTemplate jdbc;

    @Autowired private UserRepository users;

    @Autowired private CourseRepository courses;

    @Autowired private EnrollmentRepository enrollments;

    @Test
    void initialMigrationIsRecordedAndDoesNotRunAgain() {
        assertEquals("3", flyway.info().current().getVersion().toString());
        assertEquals(
                1,
                jdbc.queryForObject(
                        "SELECT count(*) FROM flyway_schema_history WHERE version = '1' AND"
                                + " success",
                        Integer.class));
        assertEquals(0, flyway.migrate().migrationsExecuted);
    }

    @Test
    void migratedTablesSupportRepositoriesAndEnforceConstraints() {
        User user =
                users.save(
                        User.builder()
                                .name("Migration test user")
                                .email(UUID.randomUUID() + "@example.test")
                                .userType(UserType.STUDENT)
                                .build());
        Course course = null;
        try {
            course =
                    courses.save(
                            Course.builder()
                                    .name("Migration test course")
                                    .description("Created through JPA")
                                    .build());
            assertEquals(user.getEmail(), users.findById(user.getId()).orElseThrow().getEmail());
            assertEquals(
                    UserType.STUDENT, users.findById(user.getId()).orElseThrow().getUserType());
            assertEquals(
                    course.getDescription(),
                    courses.findById(course.getId()).orElseThrow().getDescription());

            Enrollment enrollment =
                    enrollments.save(Enrollment.builder().user(user).course(course).build());
            assertEquals(
                    EnrollmentStatus.ENROLLED,
                    enrollments.findById(enrollment.getId()).orElseThrow().getStatus());
            assertEquals(
                    "ENROLLED",
                    jdbc.queryForObject(
                            "SELECT status FROM enrollments WHERE id = ?",
                            String.class,
                            enrollment.getId()));

            Long userId = user.getId();
            Long courseId = course.getId();
            assertThrows(
                    DataIntegrityViolationException.class,
                    () ->
                            jdbc.update(
                                    "INSERT INTO enrollments (user_id, course_id, status,"
                                            + " business_key) VALUES (?, ?, ?, 'constraint-test')",
                                    userId,
                                    courseId,
                                    "UNKNOWN"));
            assertThrows(
                    DataIntegrityViolationException.class,
                    () ->
                            jdbc.update(
                                    "INSERT INTO enrollments (user_id, course_id, status,"
                                            + " business_key) VALUES (?, ?, ?, 'constraint-test')",
                                    -1L,
                                    courseId,
                                    "ENROLLED"));
            assertThrows(
                    DataIntegrityViolationException.class,
                    () ->
                            jdbc.update(
                                    "INSERT INTO enrollments (user_id, course_id, status,"
                                            + " business_key) VALUES (?, ?, ?, 'constraint-test')",
                                    userId,
                                    -1L,
                                    "ENROLLED"));
        } finally {
            jdbc.update("DELETE FROM enrollments WHERE user_id = ?", user.getId());
            if (course != null) {
                jdbc.update("DELETE FROM courses WHERE id = ?", course.getId());
            }
            jdbc.update("DELETE FROM users WHERE id = ?", user.getId());
        }
    }
}
