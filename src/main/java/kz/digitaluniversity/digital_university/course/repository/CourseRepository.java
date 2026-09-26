package kz.digitaluniversity.digital_university.course.repository;

import kz.digitaluniversity.digital_university.course.entity.Course;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CourseRepository extends JpaRepository<Course, Long> {
}
