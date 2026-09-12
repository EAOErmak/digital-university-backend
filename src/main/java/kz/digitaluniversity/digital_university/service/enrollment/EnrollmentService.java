package kz.digitaluniversity.digital_university.service.enrollment;

import kz.digitaluniversity.digital_university.controller.CourseController;
import kz.digitaluniversity.digital_university.entity.Course;
import kz.digitaluniversity.digital_university.entity.Enrollment;
import kz.digitaluniversity.digital_university.entity.Student;
import kz.digitaluniversity.digital_university.repository.CourseRepository;
import kz.digitaluniversity.digital_university.repository.EnrollmentRepository;
import kz.digitaluniversity.digital_university.repository.StudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@RequiredArgsConstructor
@Service
public class EnrollmentService {
    private final EnrollmentRepository enrollmentRepository;
    private final StudentRepository studentRepository;
    private final CourseRepository courseRepository;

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
}
