package kz.digitaluniversity.digital_university.auth;

import kz.digitaluniversity.digital_university.auth.dto.*;
import kz.digitaluniversity.digital_university.auth.service.*;
import kz.digitaluniversity.digital_university.user.entity.UserType;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "spring.config.import=")
@ActiveProfiles("test")
@Transactional
class AuthPersistenceTests {
    @Autowired AuthService auth;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired JwtDecoder decoder;

    @Test
    void registeredCredentialsPersistAndCanAuthenticate() {
        String email = UUID.randomUUID() + "@example.test";
        AuthResponse response = auth.register(new RegisterRequest("Dana", email.toUpperCase(), "password123"));
        var stored = users.findById(response.userId()).orElseThrow();
        String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE id = ?", String.class, stored.getId());
        assertTrue(passwords.matches("password123", hash));
        assertEquals(email, stored.getEmail());
        assertEquals(UserType.STUDENT, stored.getUserType());
        var token = decoder.decode(auth.login(new LoginRequest(email, "password123")).accessToken());
        assertEquals(stored.getId().toString(), token.getSubject());
        assertEquals("STUDENT", token.getClaimAsString("role"));
    }

    @Test
    void databaseRejectsDuplicateEmailRegardlessOfCaseAndWhitespace() {
        String email = UUID.randomUUID() + "@example.test";
        auth.register(new RegisterRequest("Dana", email, "password123"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO users (email, name, user_type) VALUES (?, ?, ?)",
                " " + email.toUpperCase() + " ", "Duplicate", "STUDENT"));
    }
}
