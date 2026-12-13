package kz.digitaluniversity.digital_university.enrollment.persistence;

import jakarta.persistence.*;

import kz.digitaluniversity.digital_university.course.entity.Course;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentStatus;
import kz.digitaluniversity.digital_university.user.entity.User;

import lombok.*;

import java.util.UUID;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
@Entity
@Table(name = "enrollments")
public class Enrollment {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "business_key", nullable = false, unique = true)
    private String businessKey;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Builder.Default
    @Convert(converter = EnrollmentStatusConverter.class)
    @Column(nullable = false)
    private EnrollmentStatus status = EnrollmentStatus.ENROLLED;

    @Version private long version;

    @PrePersist
    void businessKey() {
        if (businessKey == null && user != null && course != null)
            businessKey = user.getId() + ":" + course.getId();
    }
}
