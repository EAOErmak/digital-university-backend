package kz.digitaluniversity.digital_university.course.repository;

import kz.digitaluniversity.digital_university.course.entity.Course;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class CourseRepository {
    private final JdbcTemplate jdbc;

    public CourseRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<Course> MAPPER = (rs, i) -> Course.builder()
            .id(rs.getLong("id"))
            .name(rs.getString("name"))
            .description(rs.getString("description"))
            .build();

    public Course save(Course course) {
        Long id = jdbc.queryForObject(
                "INSERT INTO courses (name, description) VALUES (?, ?) RETURNING id",
                Long.class,
                course.getName(), course.getDescription());
        course.setId(id);
        return course;
    }

    public Optional<Course> findById(Long id) {
        return jdbc.query(
                "SELECT id, name, description FROM courses WHERE id = ?",
                MAPPER, id).stream().findFirst();
    }

    public List<Course> findAll() {
        return jdbc.query(
                "SELECT id, name, description FROM courses ORDER BY id",
                MAPPER);
    }
}
