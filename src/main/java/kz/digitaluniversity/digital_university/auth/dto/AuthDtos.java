package kz.digitaluniversity.digital_university.auth.dto;

public final class AuthDtos {
    private AuthDtos() {
    }

    public record RegisterRequest(String name, String email, String password) {
    }

    public record LoginRequest(String email, String password) {
    }

    public record GoogleLoginRequest(String idToken) {
    }

    public record AuthResponse(String token, String role, String name, Long userId, long expiresAt) {
    }
}
