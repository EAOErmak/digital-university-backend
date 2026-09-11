package kz.digitaluniversity.digital_university.student;

import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class StudentService {

    private final Map<Long, Student> students = new HashMap<>();
    private final AtomicLong idGenerator = new AtomicLong(1);

    public Student createStudent(String name, String email) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Name cannot be empty");
        }

        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email cannot be empty");
        }

        boolean emailExists = students.values().stream()
                .anyMatch(student -> student.getEmail().equalsIgnoreCase(email));

        if (emailExists) {
            throw new DuplicateEmailException(
                    "Student with email " + email + " already exists"
            );
        }

        Long id = idGenerator.getAndIncrement();

        Student student = new Student(id, name, email);
        students.put(id, student);

        return student;
    }

    public Student getStudentById(Long id) {
        Student student = students.get(id);

        if (student == null) {
            throw new StudentNotFoundException(
                    "Student with id " + id + " not found"
            );
        }

        return student;
    }
}