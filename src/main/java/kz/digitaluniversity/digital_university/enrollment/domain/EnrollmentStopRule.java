package kz.digitaluniversity.digital_university.enrollment.domain;

public class EnrollmentStopRule implements EnrollmentRule {

    @Override
    public void check(
            EnrollmentStatus from,
            EnrollmentStatus to,
            Long userId,
            Long courseId
    ) {
        if (userId == null || courseId == null) {
            throw new IllegalStateException(
                    "Enrollment must reference a user and a course"
            );
        }
    }
}
