package kz.digitaluniversity.digital_university;

import kz.digitaluniversity.digital_university.course.entity.Course;
import kz.digitaluniversity.digital_university.course.repository.CourseRepository;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentStatus;
import kz.digitaluniversity.digital_university.enrollment.entity.Enrollment;
import kz.digitaluniversity.digital_university.enrollment.repository.EnrollmentRepository;
import kz.digitaluniversity.digital_university.user.entity.Student;
import kz.digitaluniversity.digital_university.user.repository.StudentRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(properties = "spring.config.import=")
@ActiveProfiles("test")
class FlywayMigrationTests {

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private StudentRepository students;

    @Autowired
    private CourseRepository courses;

    @Autowired
    private EnrollmentRepository enrollments;

    @Test
    void initialMigrationIsRecordedAndDoesNotRunAgain() {
        assertEquals("1", flyway.info().current().getVersion().toString());
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE version = '1' AND success",
                Integer.class));
        assertEquals(0, flyway.migrate().migrationsExecuted);
    }

    @Test
    void migratedTablesSupportRepositoriesAndEnforceConstraints() {
        Student student = students.save(Student.builder()
                .name("Migration test student")
                .email(UUID.randomUUID() + "@example.test")
                .build());
        Course course = null;
        try {
            course = courses.save(Course.builder()
                    .name("Migration test course")
                    .description("Created through JDBC")
                    .build());
            assertEquals(student.getEmail(), students.findById(student.getId()).orElseThrow().getEmail());
            assertEquals(course.getDescription(), courses.findById(course.getId()).orElseThrow().getDescription());

            Enrollment enrollment = enrollments.save(Enrollment.builder()
                    .student(student)
                    .course(course)
                    .build());
            assertEquals(EnrollmentStatus.ENROLLED,
                    enrollments.findById(enrollment.getId()).orElseThrow().getStatus());
            assertEquals("ENROLLED", jdbc.queryForObject(
                    "SELECT status FROM enrollments WHERE id = ?", String.class, enrollment.getId()));

            Long studentId = student.getId();
            Long courseId = course.getId();
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                    "INSERT INTO enrollments (student_id, course_id, status) VALUES (?, ?, ?)",
                    studentId, courseId, "UNKNOWN"));
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                    "INSERT INTO enrollments (student_id, course_id, status) VALUES (?, ?, ?)",
                    -1L, courseId, "ENROLLED"));
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                    "INSERT INTO enrollments (student_id, course_id, status) VALUES (?, ?, ?)",
                    studentId, -1L, "ENROLLED"));
        } finally {
            jdbc.update("DELETE FROM enrollments WHERE student_id = ?", student.getId());
            if (course != null) {
                jdbc.update("DELETE FROM courses WHERE id = ?", course.getId());
            }
            jdbc.update("DELETE FROM students WHERE id = ?", student.getId());
        }
    }
}
