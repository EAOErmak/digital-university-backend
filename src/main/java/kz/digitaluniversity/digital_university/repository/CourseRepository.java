package kz.digitaluniversity.digital_university.repository;

import kz.digitaluniversity.digital_university.entity.Course;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CourseRepository extends JpaRepository<Course, Long> {
}
