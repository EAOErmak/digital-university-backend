package kz.digitaluniversity.digital_university.auth.dto;

public record AuthResponse(String accessToken, String tokenType, long expiresIn, Long userId) {
}
