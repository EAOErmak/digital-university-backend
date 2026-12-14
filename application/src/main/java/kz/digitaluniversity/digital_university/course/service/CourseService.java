package kz.digitaluniversity.digital_university.course.service;

import kz.digitaluniversity.digital_university.course.entity.Course;
import kz.digitaluniversity.digital_university.course.repository.CourseRepository;
import org.springframework.stereotype.Service;
import lombok.RequiredArgsConstructor;

import java.util.List;


@RequiredArgsConstructor
@Service
public class CourseService {

    private final CourseRepository courseRepository;

    public Course createCourse(String name, String description) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Название курса не может быть пустым");
        }

        Course course = Course.builder()
                .name(name)
                .description(description)
                .build();

        return courseRepository.save(course);
    }

    public Course getCourseById(Long id) {
        return courseRepository.findById(id)
                .orElseThrow(() -> new CourseNotFoundException("Курс с id=" + id + " не найден"));
    }

    public Course updateCourse(Long id, String name, String description) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Название курса не может быть пустым");
        }

        Course course = getCourseById(id);
        course.setName(name);
        course.setDescription(description);
        return courseRepository.save(course);
    }

    public List<Course> getListCourses() {
        return courseRepository.findAll();
    }

}