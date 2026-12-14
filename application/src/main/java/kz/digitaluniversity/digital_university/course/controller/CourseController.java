package kz.digitaluniversity.digital_university.course.controller;

import jakarta.validation.Valid;
import kz.digitaluniversity.digital_university.course.dto.CreateCourseRequestDto;
import kz.digitaluniversity.digital_university.course.entity.Course;
import kz.digitaluniversity.digital_university.course.service.CourseService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/v1/courses")
@RequiredArgsConstructor
public class CourseController {
    private final CourseService service;

    @GetMapping
    public List<CourseResponse> list() {
        return service.getListCourses().stream().map(CourseResponse::from).toList();
    }

    @GetMapping("/{id}")
    public CourseResponse get(@PathVariable Long id) {
        return CourseResponse.from(service.getCourseById(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('TEACHER')")
    public ResponseEntity<CourseResponse> create(@Valid @RequestBody CreateCourseRequestDto request) {
        var course = service.createCourse(request.getName(), request.getDescription());
        var response = CourseResponse.from(course);
        return ResponseEntity.created(URI.create("/api/v1/courses/" + course.getId())).body(response);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('TEACHER')")
    public CourseResponse update(
            @PathVariable Long id, @Valid @RequestBody CreateCourseRequestDto request) {
        return CourseResponse.from(service.updateCourse(id, request.getName(), request.getDescription()));
    }

    public record CourseResponse(Long id, String name, String description) {
        static CourseResponse from(Course course) {
            return new CourseResponse(course.getId(), course.getName(), course.getDescription());
        }
    }
}
