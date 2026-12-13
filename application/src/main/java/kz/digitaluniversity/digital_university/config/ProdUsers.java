package kz.digitaluniversity.digital_university.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;

@Configuration
@Profile("prod")
public class ProdUsers {
    @Bean
    UserDetailsService prodUserDetailsService(
            @Value("${app.accounts.student-hash}") String student,
            @Value("${app.accounts.teacher-hash}") String teacher) {
        if (!student.matches("\\$2[aby]\\$\\d{2}\\$.{53}")
                || !teacher.matches("\\$2[aby]\\$\\d{2}\\$.{53}"))
            throw new IllegalArgumentException("Production accounts require BCrypt hashes");
        return new InMemoryUserDetailsManager(
                User.withUsername("student").password(student).roles("STUDENT").build(),
                User.withUsername("teacher").password(teacher).roles("TEACHER").build());
    }
}
