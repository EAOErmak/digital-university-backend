package kz.digitaluniversity.digital_university.enrollment.domain;

public interface EnrollmentApproval {
    void approve(EnrollmentId id, EnrollmentStatus target, String actor);
}
