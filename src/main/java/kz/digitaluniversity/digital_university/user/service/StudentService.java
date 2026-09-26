package kz.digitaluniversity.digital_university.user.service;

import kz.digitaluniversity.digital_university.user.entity.Student;
import kz.digitaluniversity.digital_university.user.repository.StudentRepository;
import org.springframework.stereotype.Service;
import lombok.RequiredArgsConstructor;

import java.util.List;

@RequiredArgsConstructor
@Service
public class StudentService {

    private final StudentRepository studentRepository;

    public Student createStudent(String name, String email) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Имя студента не может быть пустым");
        }

        Student student = Student.builder()
                .name(name)
                .email(email)
                .build();

        return studentRepository.save(student);
    }

    public Student getStudentById(Long id) {
        return studentRepository.findById(id)
                .orElseThrow(() -> new StudentNotFoundException("Студент с id=" + id + " не найден"));
    }

    public List<Student> getListStudents() {
        return studentRepository.findAll();
    }
}
