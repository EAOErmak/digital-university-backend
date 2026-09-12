package kz.digitaluniversity.digital_university.controller;

import kz.digitaluniversity.digital_university.dto.CreateStudentRequestDto;
import kz.digitaluniversity.digital_university.entity.Student;
import kz.digitaluniversity.digital_university.service.student.StudentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Controller
@RestController
@RequestMapping("/student")
@RequiredArgsConstructor
public class StudentController {
    private final StudentService studentService;

    @PostMapping
    public Student createStudent(@RequestBody CreateStudentRequestDto request){
        return studentService.createStudent(request.getName(), request.getDescription());
    }
    @GetMapping("/{id}")
    public Student getStudent(@PathVariable Long id){
        return studentService.getStudentById(id);
    }

    @GetMapping("/all")
    public List<Student> getAllStudents(){
        return studentService.getListStudents();
    }
}
