package kz.digitaluniversity.digital_university.enrollment.domain;

public interface EnrollmentRule {

    void check(
            EnrollmentStatus from,
            EnrollmentStatus to,
            Long studentId,
            Long courseId
    );
}