package kz.digitaluniversity.digital_university.auth.controller;

import jakarta.validation.Valid;

import kz.digitaluniversity.digital_university.auth.dto.*;
import kz.digitaluniversity.digital_university.auth.service.AuthService;
import kz.digitaluniversity.digital_university.user.entity.User;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class AuthController {
    private final AuthService service;
    private final UserRepository userRepository;

    @PostMapping({"/api/v1/auth/login", "/auth/login"})
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return service.login(request);
    }

    @PostMapping({"/api/v1/auth/register", "/auth/register"})
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return service.register(request);
    }

    @GetMapping("/api/me")
    public Me me(Authentication actor) {
        var profile = userRepository.findByEmailIgnoreCase(actor.getName());
        return new Me(
                profile.map(User::getId).orElse(null),
                actor.getName(),
                profile.map(User::getName).orElse(actor.getName()),
                profile.map(User::getEmail).orElse(null),
                actor.getAuthorities().stream().map(a -> a.getAuthority()).toList());
    }

    public record Me(Long userId, String username, String name, String email, List<String> authorities) {}
}
