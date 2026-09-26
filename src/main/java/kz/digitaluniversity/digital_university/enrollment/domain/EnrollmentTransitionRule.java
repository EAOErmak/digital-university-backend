package kz.digitaluniversity.digital_university.enrollment.domain;

import java.util.Objects;

public class EnrollmentTransitionRule implements EnrollmentRule {

    @Override
    public void check(
            EnrollmentStatus from,
            EnrollmentStatus to,
            Long studentId,
            Long courseId
    ) {
        Objects.requireNonNull(from, "Current status is required");
        Objects.requireNonNull(to, "Target status is required");

        boolean allowed = switch (from) {
            case ENROLLED ->
                    to == EnrollmentStatus.STUDYING;

            case STUDYING ->
                    to == EnrollmentStatus.COMPLETED
                            || to == EnrollmentStatus.FAILED;

            case COMPLETED, FAILED -> false;
        };

        if (!allowed) {
            throw new IllegalStateException(
                    "Forbidden transition: " + from + " -> " + to
            );
        }
    }
}
