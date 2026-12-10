package kz.digitaluniversity.digital_university.auth.controller;

import kz.digitaluniversity.digital_university.auth.dto.AuthDtos.AuthResponse;
import kz.digitaluniversity.digital_university.auth.dto.AuthDtos.GoogleLoginRequest;
import kz.digitaluniversity.digital_university.auth.dto.AuthDtos.LoginRequest;
import kz.digitaluniversity.digital_university.auth.dto.AuthDtos.RegisterRequest;
import kz.digitaluniversity.digital_university.auth.exception.AuthException;
import kz.digitaluniversity.digital_university.auth.exception.EmailAlreadyUsedException;
import kz.digitaluniversity.digital_university.auth.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@RequestBody RegisterRequest request) {
        return authService.register(request.name(), request.email(), request.password());
    }

    @PostMapping("/login")
    public AuthResponse login(@RequestBody LoginRequest request) {
        return authService.login(request.email(), request.password());
    }

    @PostMapping("/google")
    public AuthResponse google(@RequestBody GoogleLoginRequest request) {
        return authService.loginWithGoogle(request.idToken());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> badRequest(IllegalArgumentException e) {
        return Map.of("error", e.getMessage());
    }

    @ExceptionHandler(AuthException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public Map<String, String> unauthorized(AuthException e) {
        return Map.of("error", e.getMessage());
    }

    @ExceptionHandler(EmailAlreadyUsedException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> conflict(EmailAlreadyUsedException e) {
        return Map.of("error", e.getMessage());
    }
}
