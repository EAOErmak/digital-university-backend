package kz.digitaluniversity.digital_university.auth.service;

import kz.digitaluniversity.digital_university.auth.dto.*;

import lombok.RequiredArgsConstructor;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserDetailsService users;
    private final PasswordEncoder passwords;
    private final JwtService jwt;

    public AuthResponse login(LoginRequest request) {
        try {
            var user = users.loadUserByUsername(request.username());
            if (!user.isEnabled() || !passwords.matches(request.password(), user.getPassword()))
                throw new BadCredentialsException("bad username or password");
            return jwt.issue(user);
        } catch (UsernameNotFoundException ex) {
            throw new BadCredentialsException("bad username or password");
        }
    }
}
