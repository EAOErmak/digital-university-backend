package kz.digitaluniversity.digital_university.enrollment.service;

import kz.digitaluniversity.digital_university.course.entity.Course;
import kz.digitaluniversity.digital_university.enrollment.entity.Enrollment;
import kz.digitaluniversity.digital_university.user.entity.User;
import kz.digitaluniversity.digital_university.course.repository.CourseRepository;
import kz.digitaluniversity.digital_university.enrollment.repository.EnrollmentRepository;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@RequiredArgsConstructor
@Service
public class EnrollmentService {
    private final EnrollmentRepository enrollmentRepository;
    private final UserRepository userRepository;
    private final CourseRepository courseRepository;

    public Enrollment createEnrollment(Long student_id, Long course_id){
        User student = userRepository.findById(student_id)
                .orElseThrow(() -> new IllegalArgumentException("Student not found"));
        Course course = courseRepository.findById(course_id)
                .orElseThrow(() -> new IllegalArgumentException("Student not found"));

        Enrollment enrollment = Enrollment.builder()
                .student(student)
                .course(course)
                .build();

        enrollmentRepository.save(enrollment);

        return enrollment;
    }
    public List<Enrollment> getEnrollmentsByStudent(Long student_id){
        User student = userRepository.findById(student_id)
                .orElseThrow(() -> new IllegalArgumentException("Student not found"));

        return  enrollmentRepository.findAllByStudentId(student_id);
    }
    public List<Enrollment> getEnrollmentsByCourse(Long course_id){
        User student = userRepository.findById(course_id)
                .orElseThrow(() -> new IllegalArgumentException("Student not found"));

        return  enrollmentRepository.findAllByCourseId(course_id);
    }
}
