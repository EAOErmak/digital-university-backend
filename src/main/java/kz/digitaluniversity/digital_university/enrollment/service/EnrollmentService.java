package kz.digitaluniversity.digital_university.enrollment.service;

import kz.digitaluniversity.digital_university.course.entity.Course;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentRule;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentStatus;
import kz.digitaluniversity.digital_university.enrollment.entity.Enrollment;
import kz.digitaluniversity.digital_university.user.entity.Student;
import kz.digitaluniversity.digital_university.course.repository.CourseRepository;
import kz.digitaluniversity.digital_university.enrollment.repository.EnrollmentRepository;
import kz.digitaluniversity.digital_university.user.repository.StudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@RequiredArgsConstructor
@Service
public class EnrollmentService {
    private final EnrollmentRepository enrollmentRepository;
    private final StudentRepository studentRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRule rules;

    public Enrollment createEnrollment(Long student_id, Long course_id){
        Student student = studentRepository.findById(student_id)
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
        Student student = studentRepository.findById(student_id)
                .orElseThrow(() -> new IllegalArgumentException("Student not found"));

        return  enrollmentRepository.findAllByStudentId(student_id);
    }
    public List<Enrollment> getEnrollmentsByCourse(Long course_id){
        Student student = studentRepository.findById(course_id)
                .orElseThrow(() -> new IllegalArgumentException("Student not found"));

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
