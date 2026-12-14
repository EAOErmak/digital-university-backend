package kz.digitaluniversity.digital_university.enrollment.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateEnrollmentRequestDto(
        @NotNull @Positive Long userId, @NotNull @Positive Long courseId) {}
