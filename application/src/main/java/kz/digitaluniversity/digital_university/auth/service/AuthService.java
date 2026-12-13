package kz.digitaluniversity.digital_university.auth.service;

import kz.digitaluniversity.digital_university.auth.dto.*;
import kz.digitaluniversity.digital_university.user.entity.User;
import kz.digitaluniversity.digital_university.user.entity.UserType;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserDetailsService users;
    private final UserRepository userRepository;
    private final PasswordEncoder passwords;
    private final JwtService jwt;

    public AuthResponse login(LoginRequest request) {
        String identifier = request.username().strip();
        UserDetails user = loadUser(identifier);
        if (!user.isEnabled()
                || user.getPassword() == null
                || user.getPassword().isBlank()
                || !passwords.matches(request.password(), user.getPassword()))
            throw new BadCredentialsException("bad username or password");
        return jwt.issue(user);
    }

    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(email)) throw new DuplicateEmailException();

        User user =
                User.builder()
                        .email(email)
                        .name(request.name().strip())
                        .passwordHash(passwords.encode(request.password()))
                        .userType(UserType.STUDENT)
                        .build();
        return persistAndIssue(user);
    }

    private AuthResponse persistAndIssue(User user) {
        try {
            User saved = userRepository.saveAndFlush(user);
            return jwt.issue(principal(saved));
        } catch (DataIntegrityViolationException ex) {
            if (isEmailUniqueViolation(ex)) throw new DuplicateEmailException();
            throw ex;
        }
    }

    private UserDetails loadUser(String identifier) {
        try {
            return users.loadUserByUsername(identifier);
        } catch (UsernameNotFoundException ex) {
            return userRepository
                    .findByEmailIgnoreCase(identifier)
                    .map(AuthService::principal)
                    .orElseThrow(() -> new BadCredentialsException("bad username or password"));
        }
    }

    private static UserDetails principal(User user) {
        String password = user.getPasswordHash() == null ? "" : user.getPasswordHash();
        return org.springframework.security.core.userdetails.User.withUsername(user.getEmail())
                .password(password)
                .roles(user.getUserType().name())
                .build();
    }

    private static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static boolean isEmailUniqueViolation(DataIntegrityViolationException exception) {
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException violation)
                return "users_email_unique".equals(violation.getConstraintName());
            cause = cause.getCause();
        }
        return false;
    }
}
