package kz.digitaluniversity.digital_university.enrollment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EnrollmentPolicyTest {

    @ParameterizedTest
    @CsvSource({
        "ENROLLED, STUDYING, true",
        "STUDYING, COMPLETED, true",
        "ENROLLED, COMPLETED, false",
        "COMPLETED, STUDYING, false"
    })
    void matchesFourReadmeRows(String fromName, String toName, boolean allowed) {
        var from = EnrollmentStatus.valueOf(fromName);
        var to = EnrollmentStatus.valueOf(toName);
        if (allowed) {
            assertEquals(to, EnrollmentPolicy.move(from, to));
        } else {
            assertThrows(IllegalStateException.class, () -> EnrollmentPolicy.move(from, to));
        }
    }

    @Test
    void failedIsAnAllowedOutcomeAndATerminalStatus() {
        assertEquals(
                EnrollmentStatus.FAILED,
                EnrollmentPolicy.move(EnrollmentStatus.STUDYING, EnrollmentStatus.FAILED));
        for (EnrollmentStatus target : EnrollmentStatus.values()) {
            assertThrows(
                    IllegalStateException.class,
                    () -> EnrollmentPolicy.move(EnrollmentStatus.FAILED, target));
        }
    }

    @Test
    void rejectsMissingStatuses() {
        assertThrows(
                NullPointerException.class,
                () -> EnrollmentPolicy.move(null, EnrollmentStatus.STUDYING));
        assertThrows(
                NullPointerException.class,
                () -> EnrollmentPolicy.move(EnrollmentStatus.ENROLLED, null));
    }
}
