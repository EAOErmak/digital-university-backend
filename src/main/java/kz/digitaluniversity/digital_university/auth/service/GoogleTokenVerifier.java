package kz.digitaluniversity.digital_university.auth.service;

import kz.digitaluniversity.digital_university.auth.exception.AuthException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class GoogleTokenVerifier {
    private static final String GOOGLE_KEYS = "https://www.googleapis.com/oauth2/v3/certs";
    private static final Set<String> ISSUERS =
            Set.of("https://accounts.google.com", "accounts.google.com");

    public record GoogleProfile(String email, String name) {
    }

    private final String clientId;
    private final NimbusJwtDecoder decoder;

    public GoogleTokenVerifier(@Value("${app.google.client-id:}") String clientId) {
        this.clientId = clientId;
        this.decoder = NimbusJwtDecoder.withJwkSetUri(GOOGLE_KEYS).build();
        this.decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefault(), issuerAndAudience()));
    }

    private OAuth2TokenValidator<Jwt> issuerAndAudience() {
        return jwt -> {
            String issuer = jwt.getClaimAsString("iss");
            if (issuer == null || !ISSUERS.contains(issuer)) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Wrong issuer", null));
            }
            if (jwt.getAudience() == null || !jwt.getAudience().contains(clientId)) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Token was issued for another application", null));
            }
            return OAuth2TokenValidatorResult.success();
        };
    }

    public GoogleProfile verify(String idToken) {
        if (clientId.isBlank()) {
            throw new IllegalArgumentException("Google login is not configured (GOOGLE_CLIENT_ID is empty)");
        }
        if (idToken == null || idToken.isBlank()) {
            throw new IllegalArgumentException("idToken is required");
        }
        Jwt jwt;
        try {
            jwt = decoder.decode(idToken);
        } catch (JwtException e) {
            throw new AuthException("Invalid Google token");
        }
        String email = jwt.getClaimAsString("email");
        if (email == null || !Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified"))) {
            throw new AuthException("Google account email is not verified");
        }
        String name = jwt.getClaimAsString("name");
        return new GoogleProfile(email, name == null || name.isBlank() ? email : name);
    }
}
