package kz.digitaluniversity.digital_university.controller;

import kz.digitaluniversity.digital_university.dto.CreateCourseRequestDto;
import kz.digitaluniversity.digital_university.entity.Course;
import kz.digitaluniversity.digital_university.service.course.CourseService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Controller
@RestController
@RequestMapping("/course")
@RequiredArgsConstructor
public class CourseController {
    private final CourseService courseService;

    @PostMapping
    public Course createCourse(@RequestBody CreateCourseRequestDto request){
        return courseService.createCourse(request.getName(), request.getDescription());
    }
    @GetMapping("/{id}")
    public Course getCourse(@PathVariable Long id){
        return courseService.getCourseById(id);
    }

    @GetMapping("/all")
    public List<Course> getAllCourses(){
        return courseService.getListCourses();
    }
}
