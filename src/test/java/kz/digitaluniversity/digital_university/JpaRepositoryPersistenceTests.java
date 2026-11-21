package kz.digitaluniversity.digital_university;

import kz.digitaluniversity.digital_university.course.entity.Course;
import kz.digitaluniversity.digital_university.course.repository.CourseRepository;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentStatus;
import kz.digitaluniversity.digital_university.enrollment.entity.Enrollment;
import kz.digitaluniversity.digital_university.enrollment.repository.EnrollmentRepository;
import kz.digitaluniversity.digital_university.enrollment.service.EnrollmentService;
import kz.digitaluniversity.digital_university.user.entity.User;
import kz.digitaluniversity.digital_university.user.entity.UserType;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {"spring.config.import=", "spring.jpa.open-in-view=false"})
@ActiveProfiles("test")
class JpaRepositoryPersistenceTests {

    @Autowired
    private UserRepository users;

    @Autowired
    private CourseRepository courses;

    @Autowired
    private EnrollmentRepository enrollments;

    @Autowired
    private EnrollmentService enrollmentService;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> courseIds = new ArrayList<>();
    private final List<Long> enrollmentIds = new ArrayList<>();
    private User firstUser;
    private User secondUser;
    private Course firstCourse;
    private Course secondCourse;

    @BeforeEach
    void createParticipants() {
        firstUser = createUser(UserType.STUDENT);
        secondUser = createUser(UserType.TEACHER);
        firstCourse = createCourse("First course");
        secondCourse = createCourse("Second course");
    }

    @AfterEach
    void deleteTestData() {
        enrollments.deleteAllById(enrollmentIds);
        courses.deleteAllById(courseIds);
        users.deleteAllById(userIds);
    }

    @Test
    void userAndCourseUpdatesPreserveIdsAndListOrdering() {
        long userCount = users.count();
        long courseCount = courses.count();
        firstUser.setName("Updated user");
        firstUser.setEmail(UUID.randomUUID() + "@example.test");
        firstUser.setUserType(UserType.TEACHER);
        firstCourse.setName("Updated course");
        firstCourse.setDescription("Updated description");

        assertEquals(firstUser.getId(), users.save(firstUser).getId());
        assertEquals(firstCourse.getId(), courses.save(firstCourse).getId());

        User reloadedUser = users.findById(firstUser.getId()).orElseThrow();
        Course reloadedCourse = courses.findById(firstCourse.getId()).orElseThrow();
        assertEquals(firstUser.getName(), reloadedUser.getName());
        assertEquals(firstUser.getEmail(), reloadedUser.getEmail());
        assertEquals(UserType.TEACHER, reloadedUser.getUserType());
        assertEquals(firstCourse.getName(), reloadedCourse.getName());
        assertEquals(firstCourse.getDescription(), reloadedCourse.getDescription());
        assertEquals(userCount, users.count());
        assertEquals(courseCount, courses.count());

        List<Long> allUserIds = users.findAll().stream().map(User::getId).toList();
        List<Long> allCourseIds = courses.findAll().stream().map(Course::getId).toList();
        assertTrue(allUserIds.containsAll(userIds));
        assertTrue(allCourseIds.containsAll(courseIds));
        assertEquals(allUserIds.stream().sorted().toList(), allUserIds);
        assertEquals(allCourseIds.stream().sorted().toList(), allCourseIds);
        assertTrue(users.findById(Long.MAX_VALUE).isEmpty());
        assertTrue(courses.findById(Long.MAX_VALUE).isEmpty());
    }

    @Test
    void enrollmentReadsFilterAndOrderResultsWithRelatedEntitiesLoaded() {
        Enrollment first = createEnrollment(firstUser, firstCourse);
        Enrollment second = createEnrollment(secondUser, firstCourse);
        Enrollment third = createEnrollment(firstUser, secondCourse);

        Enrollment found = enrollments.findById(first.getId()).orElseThrow();
        assertEquals(EnrollmentStatus.ENROLLED, found.getStatus());
        assertRelatedEntities(found, firstUser, firstCourse);
        assertTrue(enrollments.findById(Long.MAX_VALUE).isEmpty());

        List<Enrollment> all = enrollments.findAll();
        assertEquals(all.stream().sorted(Comparator.comparing(Enrollment::getId)).toList(), all);
        List<Enrollment> testEnrollments = all.stream()
                .filter(enrollment -> enrollmentIds.contains(enrollment.getId())).toList();
        assertEquals(enrollmentIds, testEnrollments.stream().map(Enrollment::getId).toList());
        assertRelatedEntities(testEnrollments.get(0), firstUser, firstCourse);
        assertRelatedEntities(testEnrollments.get(1), secondUser, firstCourse);
        assertRelatedEntities(testEnrollments.get(2), firstUser, secondCourse);

        List<Enrollment> byUser = enrollments.findAllByUserId(firstUser.getId());
        assertEquals(List.of(first.getId(), third.getId()), byUser.stream().map(Enrollment::getId).toList());
        assertRelatedEntities(byUser.get(0), firstUser, firstCourse);
        assertRelatedEntities(byUser.get(1), firstUser, secondCourse);

        List<Enrollment> byCourse = enrollments.findAllByCourseId(firstCourse.getId());
        assertEquals(List.of(first.getId(), second.getId()), byCourse.stream().map(Enrollment::getId).toList());
        assertRelatedEntities(byCourse.get(0), firstUser, firstCourse);
        assertRelatedEntities(byCourse.get(1), secondUser, firstCourse);
        assertTrue(enrollments.findAllByUserId(Long.MAX_VALUE).isEmpty());
        assertTrue(enrollments.findAllByCourseId(Long.MAX_VALUE).isEmpty());
    }

    @Test
    void savingDetachedEnrollmentUpdatesStatusAndReferencesWithoutInserting() {
        Enrollment enrollment = createEnrollment(firstUser, firstCourse);
        long count = enrollments.count();
        Enrollment detached = enrollments.findById(enrollment.getId()).orElseThrow();
        detached.setUser(secondUser);
        detached.setCourse(secondCourse);
        detached.setStatus(EnrollmentStatus.STUDYING);

        Enrollment saved = enrollments.save(detached);

        assertEquals(enrollment.getId(), saved.getId());
        Enrollment reloaded = enrollments.findById(enrollment.getId()).orElseThrow();
        assertEquals(EnrollmentStatus.STUDYING, reloaded.getStatus());
        assertRelatedEntities(reloaded, secondUser, secondCourse);
        assertEquals(count, enrollments.count());
        assertTrue(enrollments.findAllByUserId(firstUser.getId()).isEmpty());
        assertTrue(enrollments.findAllByCourseId(firstCourse.getId()).isEmpty());
    }

    @Test
    void serviceStatusChangesCommitAndForbiddenTransitionsLeaveStoredStatusUnchanged() {
        Enrollment enrollment = enrollmentService.createEnrollment(firstUser.getId(), firstCourse.getId());
        assertNotNull(enrollment.getId());
        enrollmentIds.add(enrollment.getId());
        long count = enrollments.count();

        assertThrows(IllegalStateException.class,
                () -> enrollmentService.changeStatus(enrollment.getId(), EnrollmentStatus.COMPLETED));
        assertEquals(EnrollmentStatus.ENROLLED,
                enrollments.findById(enrollment.getId()).orElseThrow().getStatus());

        Enrollment changed = enrollmentService.changeStatus(enrollment.getId(), EnrollmentStatus.STUDYING);
        assertEquals(enrollment.getId(), changed.getId());
        assertEquals(EnrollmentStatus.STUDYING,
                enrollments.findById(enrollment.getId()).orElseThrow().getStatus());
        enrollmentService.changeStatus(enrollment.getId(), EnrollmentStatus.COMPLETED);
        assertThrows(IllegalStateException.class,
                () -> enrollmentService.changeStatus(enrollment.getId(), EnrollmentStatus.STUDYING));
        assertEquals(EnrollmentStatus.COMPLETED,
                enrollments.findById(enrollment.getId()).orElseThrow().getStatus());
        assertEquals(count, enrollments.count());
    }

    private User createUser(UserType type) {
        User user = users.save(User.builder()
                .name("JPA test user")
                .email(UUID.randomUUID() + "@example.test")
                .userType(type)
                .build());
        assertNotNull(user.getId());
        userIds.add(user.getId());
        return user;
    }

    private Course createCourse(String name) {
        Course course = courses.save(Course.builder().name(name).description("JPA test course").build());
        assertNotNull(course.getId());
        courseIds.add(course.getId());
        return course;
    }

    private Enrollment createEnrollment(User user, Course course) {
        Enrollment enrollment = enrollments.save(Enrollment.builder().user(user).course(course).build());
        assertNotNull(enrollment.getId());
        enrollmentIds.add(enrollment.getId());
        return enrollment;
    }

    private void assertRelatedEntities(Enrollment enrollment, User user, Course course) {
        assertTrue(Hibernate.isInitialized(enrollment.getUser()));
        assertTrue(Hibernate.isInitialized(enrollment.getCourse()));
        assertEquals(user.getId(), enrollment.getUser().getId());
        assertEquals(user.getName(), enrollment.getUser().getName());
        assertEquals(user.getEmail(), enrollment.getUser().getEmail());
        assertEquals(user.getUserType(), enrollment.getUser().getUserType());
        assertEquals(course.getId(), enrollment.getCourse().getId());
        assertEquals(course.getName(), enrollment.getCourse().getName());
        assertEquals(course.getDescription(), enrollment.getCourse().getDescription());
    }
}
