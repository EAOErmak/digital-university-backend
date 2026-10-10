package kz.digitaluniversity.digital_university.enrollment.service;

import kz.digitaluniversity.digital_university.course.entity.Course;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentRule;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentStatus;
import kz.digitaluniversity.digital_university.enrollment.entity.Enrollment;
import kz.digitaluniversity.digital_university.user.entity.User;
import kz.digitaluniversity.digital_university.course.repository.CourseRepository;
import kz.digitaluniversity.digital_university.enrollment.repository.EnrollmentRepository;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@RequiredArgsConstructor
@Service
public class EnrollmentService {
    private final EnrollmentRepository enrollmentRepository;
    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRule rules;

    public Enrollment createEnrollment(Long user_id, Long course_id){
        User user = userRepository.findById(user_id)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        Course course = courseRepository.findById(course_id)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        Enrollment enrollment = Enrollment.builder()
                .user(user)
                .course(course)
                .build();

        enrollmentRepository.save(enrollment);

        return enrollment;
    }
    public List<Enrollment> getEnrollmentsByUser(Long user_id){
        User user = userRepository.findById(user_id)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        return  enrollmentRepository.findAllByUserId(user_id);
    }
    public List<Enrollment> getEnrollmentsByCourse(Long course_id){
        User user = userRepository.findById(course_id)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        return  enrollmentRepository.findAllByCourseId(course_id);
    }

    @Transactional
    public Enrollment changeStatus(
            Long enrollmentId,
            EnrollmentStatus targetStatus
    ) {
        Enrollment enrollment = enrollmentRepository.findById(enrollmentId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Enrollment not found: " + enrollmentId
                ));

        Long studentId = enrollment.getStudent() == null
                ? null
                : enrollment.getStudent().getId();

        Long courseId = enrollment.getCourse() == null
                ? null
                : enrollment.getCourse().getId();

        rules.check(
                enrollment.getStatus(),
                targetStatus,
                studentId,
                courseId
        );

        enrollment.setStatus(targetStatus);

        return enrollmentRepository.save(enrollment);
    }
}
