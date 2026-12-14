package kz.digitaluniversity.digital_university.enrollment.persistence;

import jakarta.persistence.*;

import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentStatus;

@Converter
public class EnrollmentStatusConverter implements AttributeConverter<EnrollmentStatus, String> {
    public String convertToDatabaseColumn(EnrollmentStatus status) {
        return status == null ? null : status.name();
    }

    public EnrollmentStatus convertToEntityAttribute(String status) {
        return status == null ? null : EnrollmentStatus.valueOf(status);
    }
}
