package kz.digitaluniversity.digital_university.enrollment.domain;

import java.util.Objects;

public final class EnrollmentPolicy {

    private EnrollmentPolicy() {
    }

    public static EnrollmentStatus move(EnrollmentStatus from, EnrollmentStatus to) {
        Objects.requireNonNull(from, "Current status is required");
        Objects.requireNonNull(to, "Target status is required");

        boolean allowed = switch (from) {
            case ENROLLED -> to == EnrollmentStatus.STUDYING;
            case STUDYING -> to == EnrollmentStatus.COMPLETED || to == EnrollmentStatus.FAILED;
            case COMPLETED, FAILED -> false;
        };
        if (!allowed) {
            throw new IllegalStateException("Forbidden transition: " + from + " -> " + to);
        }
        return to;
    }
}
