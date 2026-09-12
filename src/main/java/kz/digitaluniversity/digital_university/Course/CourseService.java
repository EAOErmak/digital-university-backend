package kz.digitaluniversity.digital_university.Course;

import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class CourseService {

    private final Map<Long, Course> courses = new HashMap<>();
    private final AtomicLong idGenerator = new AtomicLong(1);

    public Course createCourse(String title, String description) {
        if (title.isBlank()) {
            throw new IllegalArgumentException("Название курса не может быть пустым");
        }
        Long id = idGenerator.getAndIncrement();
        Course course = new Course(id, title, description);
        courses.put(id, course);
        return course;
    }

    public Course getCourseById(Long id) {
        Course course = courses.get(id);
        if (course == null) throw new CourseNotFoundException("Курс с id=" + id + " не найден");
        return course;
    }
}

