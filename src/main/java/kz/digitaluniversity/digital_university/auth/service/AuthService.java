package kz.digitaluniversity.digital_university.auth.service;

import kz.digitaluniversity.digital_university.auth.dto.AuthDtos.AuthResponse;
import kz.digitaluniversity.digital_university.auth.exception.AuthException;
import kz.digitaluniversity.digital_university.auth.exception.EmailAlreadyUsedException;
import kz.digitaluniversity.digital_university.auth.repository.CredentialRepository;
import kz.digitaluniversity.digital_university.auth.repository.CredentialRepository.Credential;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Optional;

@Service
public class AuthService {
    private static final String LOCAL = "LOCAL";
    private static final String GOOGLE = "GOOGLE";
    private static final int MIN_PASSWORD_LENGTH = 8;

    private final CredentialRepository credentials;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final GoogleTokenVerifier googleVerifier;

    public AuthService(CredentialRepository credentials, PasswordEncoder passwordEncoder,
                       JwtService jwtService, GoogleTokenVerifier googleVerifier) {
        this.credentials = credentials;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.googleVerifier = googleVerifier;
    }

    public AuthResponse register(String name, String email, String password) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Name must not be blank");
        }
        String normalized = normalizeEmail(email);
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("Password must be at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        if (credentials.findByEmail(normalized).isPresent()) {
            throw new EmailAlreadyUsedException("Email is already registered");
        }
        try {
            Credential created = credentials.insert(name.trim(), normalized, "STUDENT",
                    passwordEncoder.encode(password), LOCAL);
            return tokenFor(created);
        } catch (DataIntegrityViolationException e) {
            throw new EmailAlreadyUsedException("Email is already registered");
        }
    }

    public AuthResponse login(String email, String password) {
        String normalized = normalizeEmail(email);
        Credential found = credentials.findByEmail(normalized)
                .filter(c -> LOCAL.equals(c.authProvider()) && c.passwordHash() != null)
                .filter(c -> password != null && passwordEncoder.matches(password, c.passwordHash()))
                .orElseThrow(() -> new AuthException("Invalid email or password"));
        return tokenFor(found);
    }

    public AuthResponse loginWithGoogle(String idToken) {
        GoogleTokenVerifier.GoogleProfile profile = googleVerifier.verify(idToken);
        String email = normalizeEmail(profile.email());
        Optional<Credential> existing = credentials.findByEmail(email);
        if (existing.isPresent()) {
            Credential account = existing.get();
            if (!GOOGLE.equals(account.authProvider())) {
                throw new EmailAlreadyUsedException(
                        "This email is registered with a password. Sign in with email and password");
            }
            return tokenFor(account);
        }
        try {
            return tokenFor(credentials.insert(profile.name(), email, "STUDENT", null, GOOGLE));
        } catch (DataIntegrityViolationException e) {
            return tokenFor(credentials.findByEmail(email).orElseThrow(() -> e));
        }
    }

    private AuthResponse tokenFor(Credential c) {
        JwtService.IssuedToken token = jwtService.issue(c.id(), c.name(), c.userType());
        return new AuthResponse(token.value(), c.userType(), c.name(), c.id(), token.expiresAt().toEpochMilli());
    }

    private static String normalizeEmail(String email) {
        if (email == null || email.isBlank() || !email.contains("@")) {
            throw new IllegalArgumentException("A valid email is required");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
