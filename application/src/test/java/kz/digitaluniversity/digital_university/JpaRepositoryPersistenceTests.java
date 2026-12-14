package kz.digitaluniversity.digital_university;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import kz.digitaluniversity.digital_university.config.DigitalUniversityApplication;
import kz.digitaluniversity.digital_university.course.entity.Course;
import kz.digitaluniversity.digital_university.course.repository.CourseRepository;
import kz.digitaluniversity.digital_university.enrollment.domain.*;
import kz.digitaluniversity.digital_university.enrollment.persistence.*;
import kz.digitaluniversity.digital_university.enrollment.service.EnrollmentService;
import kz.digitaluniversity.digital_university.user.entity.*;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

@SpringBootTest(classes = DigitalUniversityApplication.class)
@ActiveProfiles({"dev", "test"})
class JpaRepositoryPersistenceTests {
    @Autowired EnrollmentService service;
    @Autowired EnrollmentRepository rows;
    @Autowired UserRepository users;
    @Autowired CourseRepository courses;
    @Autowired PlatformTransactionManager manager;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean EnrollmentApproval approval;
    User user;
    Course course;

    @BeforeEach
    void participants() {
        user =
                users.save(
                        User.builder()
                                .name("Persistence test")
                                .email(UUID.randomUUID() + "@example.test")
                                .userType(UserType.STUDENT)
                                .build());
        course = courses.save(Course.builder().name("Java").description("Basics").build());
    }

    @AfterEach
    void clean() {
        jdbc.update("DELETE FROM enrollments WHERE user_id=?", user.getId());
        courses.deleteById(course.getId());
        users.deleteById(user.getId());
    }

    @Test
    void duplicateRegisterThrowsDomainExceptionAndLeavesFirstRow() {
        var first = service.register(user.getId(), course.getId());
        assertThrows(
                DuplicateEnrollment.class, () -> service.register(user.getId(), course.getId()));
        assertEquals(1, count());
        assertEquals(first, service.get(UUID.fromString(first.id().value())));
    }

    @Test
    void failureOfSecondStatementRollsBackFirstInsert() {
        var transaction = new TransactionTemplate(manager);
        assertThrows(
                RuntimeException.class,
                () ->
                        transaction.executeWithoutResult(
                                status -> {
                                    rows.saveAndFlush(
                                            Enrollment.builder().user(user).course(course).build());
                                    jdbc.update(
                                            "INSERT INTO"
                                                + " enrollments(user_id,course_id,status,business_key)"
                                                + " VALUES (?,?,?,?)",
                                            user.getId(),
                                            course.getId(),
                                            "UNKNOWN",
                                            "invalid-" + UUID.randomUUID());
                                }));
        assertEquals(0, count());
    }

    @Test
    void downstreamTimeoutRollsBackStatusAndSuccessfulStartPersists() {
        UUID id = UUID.fromString(service.register(user.getId(), course.getId()).id().value());
        doThrow(new DownstreamUnavailable()).when(approval).approve(any(), any(), any());
        assertThrows(DownstreamUnavailable.class, () -> service.start(id, "teacher"));
        assertEquals(EnrollmentStatus.ENROLLED, service.get(id).status());
        verify(approval, times(1)).approve(any(), any(), any());
        reset(approval);
        assertEquals(EnrollmentStatus.STUDYING, service.start(id, "teacher").status());
        assertEquals(EnrollmentStatus.STUDYING, service.get(id).status());
        service.changeStatus(id, EnrollmentStatus.COMPLETED, "teacher");
        assertThrows(IllegalStateException.class, () -> service.start(id, "teacher"));
        assertEquals(EnrollmentStatus.COMPLETED, service.get(id).status());
        assertEquals(1, count());
    }

    @Test
    void detachedUpdatesPreserveIdentityAndRelatedEntitiesLoadWithoutSession() {
        UUID id = UUID.fromString(service.register(user.getId(), course.getId()).id().value());
        var row = rows.findById(id).orElseThrow();
        assertEquals(user.getEmail(), row.getUser().getEmail());
        assertEquals(course.getName(), row.getCourse().getName());
        row.setStatus(EnrollmentStatus.STUDYING);
        rows.saveAndFlush(row);
        assertEquals(EnrollmentStatus.STUDYING, service.get(id).status());
        assertEquals(1, count());
        assertEquals(id, rows.findAllByUserId(user.getId()).getFirst().getId());
        assertEquals(id, rows.findAllByCourseId(course.getId()).getFirst().getId());
        user.setName("Updated");
        users.saveAndFlush(user);
        course.setName("Updated");
        courses.saveAndFlush(course);
        assertEquals("Updated", users.findById(user.getId()).orElseThrow().getName());
        assertEquals("Updated", courses.findById(course.getId()).orElseThrow().getName());
    }

    long count() {
        return service.count();
    }
}
