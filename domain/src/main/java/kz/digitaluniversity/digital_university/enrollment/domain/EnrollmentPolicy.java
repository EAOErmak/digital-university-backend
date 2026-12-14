package kz.digitaluniversity.digital_university.enrollment.domain;

import java.util.Objects;

public final class EnrollmentPolicy {
    private EnrollmentPolicy() {}

    public static EnrollmentStatus move(EnrollmentStatus from, EnrollmentStatus to) {
        Objects.requireNonNull(from, "Current status is required");
        Objects.requireNonNull(to, "Target status is required");
        boolean allowed =
                switch (from) {
                    case EnrollmentStatus.Enrolled ignored -> to.equals(EnrollmentStatus.STUDYING);
                    case EnrollmentStatus.Studying ignored ->
                            to.equals(EnrollmentStatus.COMPLETED)
                                    || to.equals(EnrollmentStatus.FAILED);
                    case EnrollmentStatus.Completed ignored -> false;
                    case EnrollmentStatus.Failed ignored -> false;
                };
        if (!allowed) throw new IllegalStateException("Forbidden enrollment transition");
        return to;
    }
}
