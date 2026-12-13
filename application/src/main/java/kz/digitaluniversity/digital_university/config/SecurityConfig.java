package kz.digitaluniversity.digital_university.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

import kz.digitaluniversity.digital_university.auth.service.JwtService;
import kz.digitaluniversity.digital_university.handler.ApiError;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.*;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Bean
    AuthenticationEntryPoint entryPoint(ObjectMapper mapper) {
        return (req, res, ex) -> {
            res.setStatus(401);
            res.setContentType("application/json");
            mapper.writeValue(
                    res.getOutputStream(), ApiError.of("UNAUTHENTICATED", "valid token required"));
        };
    }

    @Bean
    AccessDeniedHandler deniedHandler(ObjectMapper mapper) {
        return (req, res, ex) -> {
            res.setStatus(403);
            res.setContentType("application/json");
            mapper.writeValue(
                    res.getOutputStream(), ApiError.of("FORBIDDEN", "not allowed for your role"));
        };
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(
            @Value("${app.frontend-origin:http://localhost:5173}") String frontendOrigin) {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of(frontendOrigin));
        cors.setAllowedMethods(List.of("GET", "POST", "PATCH", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Correlation-Id"));
        cors.setExposedHeaders(List.of("X-Correlation-Id"));

        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        source.registerCorsConfiguration("/auth/**", cors);
        return source;
    }

    @Bean
    BearerTokenResolver bearerTokenResolver() {
        var standardResolver = new DefaultBearerTokenResolver();
        Set<String> publicAuthPaths =
                Set.of(
                        "/api/v1/auth/login",
                        "/api/v1/auth/register",
                        "/auth/login",
                        "/auth/register");
        return request -> {
            String path = request.getRequestURI().substring(request.getContextPath().length());
            if ("POST".equals(request.getMethod())
                    && publicAuthPaths.contains(path)) return null;
            return standardResolver.resolve(request);
        };
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            AuthenticationEntryPoint entry,
            AccessDeniedHandler denied,
            @Qualifier("corsConfigurationSource") CorsConfigurationSource cors,
            BearerTokenResolver bearerTokenResolver,
            @Qualifier("jwtDecoder") JwtDecoder applicationJwtDecoder)
            throws Exception {
        var authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return http.csrf(csrf -> csrf.disable())
                .cors(c -> c.configurationSource(cors))
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(
                        errors ->
                                errors.authenticationEntryPoint(entry).accessDeniedHandler(denied))
                .authorizeHttpRequests(
                        r ->
                                r.requestMatchers(
                                                "/",
                                                "/index.html",
                                                "/app.js",
                                                "/style.css",
                                                "/swagger-ui.html",
                                                "/swagger-ui/**",
                                                "/v3/api-docs/**")
                                        .permitAll()
                                        .requestMatchers(
                                                HttpMethod.GET,
                                                "/actuator/health",
                                                "/actuator/info")
                                        .permitAll()
                                        .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/v1/auth/login",
                                                "/auth/login")
                                        .permitAll()
                                        .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/v1/auth/register",
                                                "/auth/register")
                                        .permitAll()
                                        .requestMatchers(
                                                HttpMethod.OPTIONS, "/api/**", "/auth/**")
                                        .permitAll()
                                        .requestMatchers(
                                                HttpMethod.POST, "/api/v1/enrollments/*/start")
                                        .hasRole("TEACHER")
                                        .requestMatchers("/api/v1/**", "/api/me")
                                        .hasAnyRole("STUDENT", "TEACHER")
                                        .requestMatchers("/actuator/**")
                                        .permitAll()
                                        .anyRequest()
                                        .denyAll())
                .oauth2ResourceServer(
                        r ->
                                r.bearerTokenResolver(bearerTokenResolver)
                                        .jwt(
                                                j ->
                                                        j.decoder(applicationJwtDecoder)
                                                                .jwtAuthenticationConverter(
                                                                        converter))
                                        .authenticationEntryPoint(entry)
                                        .accessDeniedHandler(denied))
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecretKey jwtKey(@Value("${security.jwt.secret}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32)
            throw new IllegalArgumentException(
                    "CSS_JWT_SECRET must contain at least 32 UTF-8 bytes");
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey key) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(JwtService.ISSUER));
        return decoder;
    }
}
