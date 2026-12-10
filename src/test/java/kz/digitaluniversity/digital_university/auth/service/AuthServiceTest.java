package kz.digitaluniversity.digital_university.auth.service;

import kz.digitaluniversity.digital_university.auth.dto.AuthDtos.AuthResponse;
import kz.digitaluniversity.digital_university.auth.exception.AuthException;
import kz.digitaluniversity.digital_university.auth.exception.EmailAlreadyUsedException;
import kz.digitaluniversity.digital_university.auth.repository.CredentialRepository;
import kz.digitaluniversity.digital_university.auth.repository.CredentialRepository.Credential;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {
    private final CredentialRepository credentials = mock(CredentialRepository.class);
    private final JwtService jwtService = mock(JwtService.class);
    private final GoogleTokenVerifier google = mock(GoogleTokenVerifier.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder();

    private AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(credentials, encoder, jwtService, google);
        when(jwtService.issue(any(), anyString(), anyString()))
                .thenReturn(new JwtService.IssuedToken("token", Instant.now().plusSeconds(3600)));
    }

    @Test
    void registerAlwaysCreatesAStudentAndStoresAHashNotThePassword() {
        when(credentials.findByEmail("ann@example.test")).thenReturn(Optional.empty());
        when(credentials.insert(anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenAnswer(inv -> new Credential(1L, inv.getArgument(0), inv.getArgument(1),
                        inv.getArgument(2), inv.getArgument(3), inv.getArgument(4)));

        AuthResponse response = service.register("Ann", "  Ann@Example.test ", "secret123");

        assertEquals("STUDENT", response.role());
        verify(credentials).insert(eq("Ann"), eq("ann@example.test"), eq("STUDENT"),
                org.mockito.ArgumentMatchers.startsWith("$2"), eq("LOCAL"));
    }

    @Test
    void registerRejectsAnEmailThatAlreadyExists() {
        when(credentials.findByEmail("ann@example.test")).thenReturn(Optional.of(
                new Credential(1L, "Ann", "ann@example.test", "STUDENT", "hash", "LOCAL")));

        assertThrows(EmailAlreadyUsedException.class,
                () -> service.register("Ann", "ann@example.test", "secret123"));
        verify(credentials, never()).insert(anyString(), anyString(), anyString(), any(), anyString());
    }

    @Test
    void registerRejectsAShortPassword() {
        assertThrows(IllegalArgumentException.class,
                () -> service.register("Ann", "ann@example.test", "short"));
    }

    @Test
    void loginSucceedsWithTheRightPassword() {
        String hash = encoder.encode("secret123");
        when(credentials.findByEmail("ann@example.test")).thenReturn(Optional.of(
                new Credential(1L, "Ann", "ann@example.test", "TEACHER", hash, "LOCAL")));

        assertEquals("TEACHER", service.login("ann@example.test", "secret123").role());
    }

    @Test
    void loginFailsWithTheSameErrorForAWrongPasswordAndAnUnknownEmail() {
        String hash = encoder.encode("secret123");
        when(credentials.findByEmail("ann@example.test")).thenReturn(Optional.of(
                new Credential(1L, "Ann", "ann@example.test", "STUDENT", hash, "LOCAL")));
        when(credentials.findByEmail("nobody@example.test")).thenReturn(Optional.empty());

        AuthException wrongPassword = assertThrows(AuthException.class,
                () -> service.login("ann@example.test", "wrong-password"));
        AuthException unknownEmail = assertThrows(AuthException.class,
                () -> service.login("nobody@example.test", "secret123"));

        assertEquals(wrongPassword.getMessage(), unknownEmail.getMessage());
    }

    @Test
    void aGoogleAccountCannotLogInWithAPassword() {
        when(credentials.findByEmail("ann@example.test")).thenReturn(Optional.of(
                new Credential(1L, "Ann", "ann@example.test", "STUDENT", null, "GOOGLE")));

        assertThrows(AuthException.class, () -> service.login("ann@example.test", "anything123"));
    }

    @Test
    void googleLoginCreatesAStudentForANewEmail() {
        when(google.verify("id-token")).thenReturn(
                new GoogleTokenVerifier.GoogleProfile("new@example.test", "New User"));
        when(credentials.findByEmail("new@example.test")).thenReturn(Optional.empty());
        when(credentials.insert("New User", "new@example.test", "STUDENT", null, "GOOGLE"))
                .thenReturn(new Credential(5L, "New User", "new@example.test", "STUDENT", null, "GOOGLE"));

        assertEquals("STUDENT", service.loginWithGoogle("id-token").role());
    }

    @Test
    void googleLoginDoesNotTakeOverAPasswordAccount() {
        when(google.verify("id-token")).thenReturn(
                new GoogleTokenVerifier.GoogleProfile("ann@example.test", "Ann"));
        when(credentials.findByEmail("ann@example.test")).thenReturn(Optional.of(
                new Credential(1L, "Ann", "ann@example.test", "STUDENT", "hash", "LOCAL")));

        assertThrows(EmailAlreadyUsedException.class, () -> service.loginWithGoogle("id-token"));
    }
}
