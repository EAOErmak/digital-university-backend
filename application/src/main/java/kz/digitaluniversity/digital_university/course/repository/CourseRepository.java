package kz.digitaluniversity.digital_university.course.repository;

import kz.digitaluniversity.digital_university.course.entity.Course;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface CourseRepository extends JpaRepository<Course, Long> {

    @Override
    @Query("select c from Course c order by c.id")
    List<Course> findAll();
}
