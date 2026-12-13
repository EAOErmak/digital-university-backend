package kz.digitaluniversity.digital_university.auth.controller;

import jakarta.validation.Valid;

import kz.digitaluniversity.digital_university.auth.dto.*;
import kz.digitaluniversity.digital_university.auth.service.AuthService;

import lombok.RequiredArgsConstructor;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class AuthController {
    private final AuthService service;

    @PostMapping("/api/v1/auth/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return service.login(request);
    }

    @GetMapping("/api/me")
    public Me me(Authentication actor) {
        return new Me(
                actor.getName(),
                actor.getAuthorities().stream().map(a -> a.getAuthority()).toList());
    }

    public record Me(String username, List<String> authorities) {}
}
