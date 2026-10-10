package kz.digitaluniversity.digital_university.enrollment.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateEnrollmentRequestDto {
    private Long user_id;
    private Long course_id;
}
