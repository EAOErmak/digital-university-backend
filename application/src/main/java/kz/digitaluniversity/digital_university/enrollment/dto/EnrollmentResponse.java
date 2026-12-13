package kz.digitaluniversity.digital_university.enrollment.dto;

import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentView;

public record EnrollmentResponse(
        String id, String businessKey, Long userId, Long courseId, String status) {
    public static EnrollmentResponse from(EnrollmentView row) {
        return new EnrollmentResponse(
                row.id().value(),
                row.businessKey(),
                row.userId(),
                row.courseId(),
                row.status().name());
    }
}
