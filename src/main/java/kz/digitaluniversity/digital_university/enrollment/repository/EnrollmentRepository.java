package kz.digitaluniversity.digital_university.enrollment.repository;

import kz.digitaluniversity.digital_university.enrollment.entity.Enrollment;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentStatus;
import kz.digitaluniversity.digital_university.course.entity.Course;
import kz.digitaluniversity.digital_university.user.entity.User;
import kz.digitaluniversity.digital_university.user.entity.UserType;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class EnrollmentRepository {
    private final JdbcTemplate jdbc;

    public EnrollmentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final String SELECT = """
            SELECT e.id AS enrollment_id, e.status,
                   u.id AS user_id, u.name AS user_name, u.email AS user_email, u.user_type,
                   c.id AS course_id, c.name AS course_name, c.description AS course_description
            FROM enrollments e
            JOIN users u ON u.id = e.user_id
            JOIN courses c ON c.id = e.course_id
            """;

    private static final RowMapper<Enrollment> MAPPER = (rs, i) -> Enrollment.builder()
            .id(rs.getLong("enrollment_id"))
            .status(EnrollmentStatus.valueOf(rs.getString("status")))
            .user(User.builder()
                    .id(rs.getLong("user_id"))
                    .name(rs.getString("user_name"))
                    .email(rs.getString("user_email"))
                    .userType(UserType.valueOf(rs.getString("user_type")))
                    .build())
            .course(Course.builder()
                    .id(rs.getLong("course_id"))
                    .name(rs.getString("course_name"))
                    .description(rs.getString("course_description"))
                    .build())
            .build();

    public Enrollment save(Enrollment enrollment) {
        if (enrollment.getId() == null) {
            Long id = jdbc.queryForObject(
                    "INSERT INTO enrollments (user_id, course_id, status) VALUES (?, ?, ?) RETURNING id",
                    Long.class,
                    enrollment.getUser().getId(), enrollment.getCourse().getId(),
                    enrollment.getStatus().name());
            enrollment.setId(id);
        } else {
            int updated = jdbc.update(
                    "UPDATE enrollments SET user_id = ?, course_id = ?, status = ? WHERE id = ?",
                    enrollment.getUser().getId(), enrollment.getCourse().getId(),
                    enrollment.getStatus().name(), enrollment.getId());
            if (updated == 0) {
                throw new EmptyResultDataAccessException("Enrollment not found: " + enrollment.getId(), 1);
            }
        }
        return enrollment;
    }

    public Optional<Enrollment> findById(Long id) {
        return jdbc.query(SELECT + " WHERE e.id = ?", MAPPER, id).stream().findFirst();
    }

    public List<Enrollment> findAll() {
        return jdbc.query(SELECT + " ORDER BY e.id", MAPPER);
    }

    public List<Enrollment> findAllByUserId(Long userId) {
        return jdbc.query(SELECT + " WHERE e.user_id = ? ORDER BY e.id", MAPPER, userId);
    }

    public List<Enrollment> findAllByCourseId(Long courseId) {
        return jdbc.query(SELECT + " WHERE e.course_id = ? ORDER BY e.id", MAPPER, courseId);
    }
}
