package kz.digitaluniversity.digital_university.auth.service;

import kz.digitaluniversity.digital_university.auth.dto.*;
import kz.digitaluniversity.digital_university.user.entity.*;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtService jwt;

    public AuthResponse register(RegisterRequest request) {
        checkPasswordLength(request.password());
        String email = normalizeEmail(request.email());
        if (users.existsByEmailIgnoreCase(email)) {
            throw duplicateEmail();
        }
        User user = User.builder()
                .name(request.name().strip())
                .email(email)
                .passwordHash(passwords.encode(request.password()))
                .userType(UserType.STUDENT)
                .build();
        try {
            user = users.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            throw duplicateEmail();
        }
        return jwt.issue(user);
    }

    public AuthResponse login(LoginRequest request) {
        checkPasswordLength(request.password());
        User user = users.findByEmailIgnoreCase(normalizeEmail(request.email())).orElse(null);
        if (user == null || user.getPasswordHash() == null
                || !passwords.matches(request.password(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        return jwt.issue(user);
    }

    private String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private void checkPasswordLength(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at most 72 UTF-8 bytes");
        }
    }

    private ResponseStatusException duplicateEmail() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
    }
}
