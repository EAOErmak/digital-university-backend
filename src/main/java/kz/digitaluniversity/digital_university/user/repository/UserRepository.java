package kz.digitaluniversity.digital_university.user.repository;

import kz.digitaluniversity.digital_university.user.entity.User;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class UserRepository {
    private final JdbcTemplate jdbc;

    public UserRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<User> MAPPER = (rs, i) -> User.builder()
            .id(rs.getLong("id"))
            .name(rs.getString("name"))
            .email(rs.getString("email"))
            .build();

    public User save(User user) {
        Long id = jdbc.queryForObject(
                "INSERT INTO users (name, email) VALUES (?, ?) RETURNING id",
                Long.class,
                user.getName(), user.getEmail());
        user.setId(id);
        return user;
    }


    public Optional<User> findById(Long id) {
        return jdbc.query(
                "SELECT id, name, email FROM users WHERE id = ?",
                MAPPER, id).stream().findFirst();
    }

    public List<User> findAll() {
        return jdbc.query(
                "SELECT id, name, email FROM users ORDER BY id",
                MAPPER);
    }
}
