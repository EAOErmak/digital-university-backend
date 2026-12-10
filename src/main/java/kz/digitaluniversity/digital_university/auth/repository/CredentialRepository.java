package kz.digitaluniversity.digital_university.auth.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class CredentialRepository {
    public record Credential(Long id, String name, String email, String userType,
                             String passwordHash, String authProvider) {
    }

    private static final RowMapper<Credential> MAPPER = (rs, i) -> new Credential(
            rs.getLong("id"),
            rs.getString("name"),
            rs.getString("email"),
            rs.getString("user_type"),
            rs.getString("password_hash"),
            rs.getString("auth_provider"));

    private final JdbcTemplate jdbc;

    public CredentialRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Credential> findByEmail(String email) {
        return jdbc.query(
                "SELECT id, name, email, user_type, password_hash, auth_provider "
                        + "FROM users WHERE email = ?",
                MAPPER, email).stream().findFirst();
    }

    public Credential insert(String name, String email, String userType,
                             String passwordHash, String authProvider) {
        Long id = jdbc.queryForObject(
                "INSERT INTO users (name, email, user_type, password_hash, auth_provider) "
                        + "VALUES (?, ?, ?, ?, ?) RETURNING id",
                Long.class,
                name, email, userType, passwordHash, authProvider);
        return new Credential(id, name, email, userType, passwordHash, authProvider);
    }
}
