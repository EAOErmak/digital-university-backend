package kz.digitaluniversity.digital_university.enrollment.domain;

public class EnrollmentTransitionRule implements EnrollmentRule {

    @Override
    public void check(
            EnrollmentStatus from,
            EnrollmentStatus to,
            Long userId,
            Long courseId
    ) {
        EnrollmentPolicy.move(from, to);
    }
}
