package kz.digitaluniversity.digital_university.user.repository;

import kz.digitaluniversity.digital_university.user.entity.Student;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import kz.digitaluniversity.digital_university.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class StudentRepository {
    private final JdbcTemplate jdbc;

    public StudentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<Student> MAPPER = (rs, i) -> Student.builder()
            .id(rs.getLong("id"))
            .name(rs.getString("name"))
            .email(rs.getString("email"))
            .build();

    public Student save(Student student) {
        Long id = jdbc.queryForObject(
                "INSERT INTO students (name, email) VALUES (?, ?) RETURNING id",
                Long.class,
                student.getName(), student.getEmail());
        student.setId(id);
        return student;
    }


    public Optional<Student> findById(Long id) {
        return jdbc.query(
                "SELECT id, name, email FROM students WHERE id = ?",
                MAPPER, id).stream().findFirst();
    }

    public List<Student> findAll() {
        return jdbc.query(
                "SELECT id, name, email FROM students ORDER BY id",
                MAPPER);
    }
}
