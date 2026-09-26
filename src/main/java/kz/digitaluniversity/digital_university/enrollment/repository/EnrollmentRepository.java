package kz.digitaluniversity.digital_university.enrollment.repository;

import kz.digitaluniversity.digital_university.enrollment.entity.Enrollment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {
    List<Enrollment> findAllByStudentId(Long studentId);
    List<Enrollment> findAllByCourseId(Long courseId);
}
