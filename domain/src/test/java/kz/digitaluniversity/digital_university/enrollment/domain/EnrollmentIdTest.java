package kz.digitaluniversity.digital_university.enrollment.domain;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class EnrollmentIdTest {
    @Test
    void rejectsMissingId() {
        assertThrows(IllegalArgumentException.class, () -> new EnrollmentId(null));
        assertThrows(IllegalArgumentException.class, () -> new EnrollmentId(""));
        assertThrows(IllegalArgumentException.class, () -> new EnrollmentId("  "));
        assertEquals("enrollment-1", new EnrollmentId("enrollment-1").value());
    }
}
