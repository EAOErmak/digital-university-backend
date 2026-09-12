package kz.digitaluniversity.digital_university.Course;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CourseServiceTest {

    @Test
    void createsCourseSuccessfully() {
        CourseService service = new CourseService();

        Course course = service.createCourse("Java Basics", "Intro course");

        assertNotNull(course.getId());
        assertEquals("Java Basics", course.getTitle());
    }

    @Test
    void throwsWhenTitleIsBlank() {
        CourseService service = new CourseService();

        assertThrows(IllegalArgumentException.class,
                () -> service.createCourse("", "desc"));
    }

    @Test
    void findsCreatedCourseById() {
        CourseService service = new CourseService();
        Course created = service.createCourse("Spring Basics", "desc");

        Course found = service.getCourseById(created.getId());

        assertEquals(created.getId(), found.getId());
    }

    @Test
    void throwsWhenCourseNotFound() {
        CourseService service = new CourseService();

        assertThrows(CourseNotFoundException.class,
                () -> service.getCourseById(999L));
    }
}