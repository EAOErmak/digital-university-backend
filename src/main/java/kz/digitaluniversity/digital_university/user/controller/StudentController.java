package kz.digitaluniversity.digital_university.user.controller;

import kz.digitaluniversity.digital_university.user.dto.CreateStudentRequestDto;
import kz.digitaluniversity.digital_university.user.entity.Student;
import kz.digitaluniversity.digital_university.user.service.StudentService;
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
        return studentService.createStudent(request.getName(), request.getEmail());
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
