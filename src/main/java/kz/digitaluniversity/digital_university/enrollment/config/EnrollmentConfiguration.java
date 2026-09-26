package kz.digitaluniversity.digital_university.enrollment.config;

import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentRule;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentStopRule;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentTransitionRule;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class EnrollmentConfiguration {

    @Bean
    public EnrollmentRule enrollmentRule() {
        EnrollmentRule transitions = new EnrollmentTransitionRule();
        EnrollmentRule stop = new EnrollmentStopRule();

        return (from, to, studentId, courseId) -> {
            transitions.check(from, to, studentId, courseId);
            stop.check(from, to, studentId, courseId);
        };
    }
}
