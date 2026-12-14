package kz.digitaluniversity.digital_university.enrollment.domain;

public record EnrollmentView(
        EnrollmentId id, String businessKey, Long userId, Long courseId, EnrollmentStatus status) {}
