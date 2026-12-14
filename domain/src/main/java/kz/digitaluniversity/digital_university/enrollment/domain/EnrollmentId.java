package kz.digitaluniversity.digital_university.enrollment.domain;

public record EnrollmentId(String value) {
    public EnrollmentId {
        if (value == null || value.isBlank())
            throw new IllegalArgumentException("Enrollment id is required");
    }
}
