package kz.digitaluniversity.digital_university.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;

@Configuration
@Profile("dev")
public class DevUsers {
    @Bean
    UserDetailsService devUserDetailsService(
            PasswordEncoder encoder,
            @Value("${app.dev.student-password}") String student,
            @Value("${app.dev.teacher-password}") String teacher) {
        return new InMemoryUserDetailsManager(
                User.withUsername("student")
                        .password(encoder.encode(student))
                        .roles("STUDENT")
                        .build(),
                User.withUsername("teacher")
                        .password(encoder.encode(teacher))
                        .roles("TEACHER")
                        .build());
    }
}
