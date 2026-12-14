package kz.digitaluniversity.digital_university.enrollment.config;

import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentRule;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EnrollmentConfigurationTests {

    @Test
    void configuredRuleChecksTransitionsAndParticipants() {
        try (var context = new AnnotationConfigApplicationContext(EnrollmentConfiguration.class)) {
            EnrollmentRule rules = context.getBean(EnrollmentRule.class);

            assertDoesNotThrow(() -> rules.check(
                    EnrollmentStatus.ENROLLED, EnrollmentStatus.STUDYING, 1L, 2L));

            assertThrows(IllegalStateException.class, () -> rules.check(
                    EnrollmentStatus.ENROLLED, EnrollmentStatus.COMPLETED, 1L, 2L));

            assertThrows(IllegalStateException.class, () -> rules.check(
                    EnrollmentStatus.ENROLLED, EnrollmentStatus.STUDYING, null, 2L));

            assertThrows(IllegalStateException.class, () -> rules.check(
                    EnrollmentStatus.ENROLLED, EnrollmentStatus.STUDYING, 1L, null));
        }
    }
}
