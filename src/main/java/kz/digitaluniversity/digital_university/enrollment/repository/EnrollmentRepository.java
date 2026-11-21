package kz.digitaluniversity.digital_university.enrollment.repository;

import kz.digitaluniversity.digital_university.enrollment.entity.Enrollment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

    @Override
    @EntityGraph(attributePaths = {"user", "course"})
    Optional<Enrollment> findById(Long id);

    @Override
    @EntityGraph(attributePaths = {"user", "course"})
    @Query("select e from Enrollment e order by e.id")
    List<Enrollment> findAll();

    @EntityGraph(attributePaths = {"user", "course"})
    @Query("select e from Enrollment e where e.user.id = :userId order by e.id")
    List<Enrollment> findAllByUserId(@Param("userId") Long userId);

    @EntityGraph(attributePaths = {"user", "course"})
    @Query("select e from Enrollment e where e.course.id = :courseId order by e.id")
    List<Enrollment> findAllByCourseId(@Param("courseId") Long courseId);
}
