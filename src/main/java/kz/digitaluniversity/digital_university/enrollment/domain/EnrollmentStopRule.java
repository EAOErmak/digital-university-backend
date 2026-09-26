package kz.digitaluniversity.digital_university.enrollment.domain;

public class EnrollmentStopRule implements EnrollmentRule {

    @Override
    public void check(
            EnrollmentStatus from,
            EnrollmentStatus to,
            Long studentId,
            Long courseId
    ) {
        if (studentId == null || courseId == null) {
            throw new IllegalStateException(
                    "Enrollment must reference a student and a course"
            );
        }
    }
}
