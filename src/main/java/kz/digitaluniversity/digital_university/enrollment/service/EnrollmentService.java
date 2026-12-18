package kz.digitaluniversity.digital_university.enrollment.service;

import kz.digitaluniversity.digital_university.course.entity.Course;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentRule;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentStatus;
import kz.digitaluniversity.digital_university.enrollment.entity.Enrollment;
import kz.digitaluniversity.digital_university.user.entity.User;
import kz.digitaluniversity.digital_university.course.repository.CourseRepository;
import kz.digitaluniversity.digital_university.enrollment.repository.EnrollmentRepository;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import kz.digitaluniversity.eda.Outbox;
import kz.digitaluniversity.eda.UniversityEvent;

@RequiredArgsConstructor
@Service
public class EnrollmentService {
    private final EnrollmentRepository enrollmentRepository;
    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRule rules;
    private final Outbox outbox;

    @Transactional
    public Enrollment createEnrollment(Long user_id, Long course_id){
        User user = userRepository.findById(user_id)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        Course course = courseRepository.findById(course_id)
                .orElseThrow(() -> new IllegalArgumentException("Course not found"));

        Enrollment enrollment = Enrollment.builder()
                .user(user)
                .course(course)
                .build();

        Enrollment saved = enrollmentRepository.save(enrollment);
        publish("EnrollmentCreated", saved);
        return saved;
    }
    public List<Enrollment> getEnrollmentsByUser(Long user_id){
        User user = userRepository.findById(user_id)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        return  enrollmentRepository.findAllByUserId(user_id);
    }
    public List<Enrollment> getEnrollmentsByCourse(Long course_id){
        courseRepository.findById(course_id)
                .orElseThrow(() -> new IllegalArgumentException("Course not found"));

        return  enrollmentRepository.findAllByCourseId(course_id);
    }

    @Transactional
    public Enrollment changeStatus(
            Long enrollmentId,
            EnrollmentStatus targetStatus
    ) {
        Enrollment enrollment = enrollmentRepository.findForUpdate(enrollmentId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Enrollment not found: " + enrollmentId
                ));

        Long userId = enrollment.getUser() == null
                ? null
                : enrollment.getUser().getId();

        Long courseId = enrollment.getCourse() == null
                ? null
                : enrollment.getCourse().getId();

        rules.check(
                enrollment.getStatus(),
                targetStatus,
                userId,
                courseId
        );

        enrollment.setStatus(targetStatus);

        Enrollment saved = enrollmentRepository.save(enrollment);
        publish("EnrollmentStatusChanged", saved);
        return saved;
    }

    private void publish(String type, Enrollment enrollment) {
        outbox.append(UniversityEvent.ENROLLMENTS, UniversityEvent.create(type,
                enrollment.getId(), enrollment.getUser().getId(), enrollment.getCourse().getId(),
                enrollment.getStatus().name()));
    }
}
