package kz.digitaluniversity.digital_university.auth.service;

import kz.digitaluniversity.digital_university.auth.dto.AuthResponse;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class JwtService {
    public static final String ISSUER = "digital-university";
    private final JwtEncoder encoder;

    public JwtService(JwtEncoder encoder) {
        this.encoder = encoder;
    }

    public AuthResponse issue(UserDetails user) {
        Instant now = Instant.now();
        var roles =
                user.getAuthorities().stream()
                        .map(a -> a.getAuthority().replaceFirst("^ROLE_", ""))
                        .toList();
        var claims =
                JwtClaimsSet.builder()
                        .issuer(ISSUER)
                        .subject(user.getUsername())
                        .issuedAt(now)
                        .expiresAt(now.plusSeconds(900))
                        .claim("roles", roles)
                        .build();
        String token =
                encoder.encode(
                                JwtEncoderParameters.from(
                                        JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                        .getTokenValue();
        return new AuthResponse(token, "Bearer", 900);
    }
}
