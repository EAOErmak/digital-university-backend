package kz.digitaluniversity.digital_university.repository;

import kz.digitaluniversity.digital_university.entity.Student;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface StudentRepository extends JpaRepository<Student, Long> {
}
