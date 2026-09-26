package kz.digitaluniversity.digital_university.user.repository;

import kz.digitaluniversity.digital_university.user.entity.Student;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface StudentRepository extends JpaRepository<Student, Long> {
}
