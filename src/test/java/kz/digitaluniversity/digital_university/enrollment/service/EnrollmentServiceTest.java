package kz.digitaluniversity.digital_university.enrollment.service;

import kz.digitaluniversity.digital_university.course.entity.Course;
import kz.digitaluniversity.digital_university.course.repository.CourseRepository;
import kz.digitaluniversity.digital_university.enrollment.config.EnrollmentConfiguration;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentStatus;
import kz.digitaluniversity.digital_university.enrollment.entity.Enrollment;
import kz.digitaluniversity.digital_university.enrollment.repository.EnrollmentRepository;
import kz.digitaluniversity.digital_university.user.entity.User;
import kz.digitaluniversity.digital_university.user.entity.UserType;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EnrollmentServiceTest {

    private final EnrollmentRepository repository = mock(EnrollmentRepository.class);
    private final EnrollmentService service = new EnrollmentService(
            repository, mock(UserRepository.class), mock(CourseRepository.class),
            new EnrollmentConfiguration().enrollmentRule(), mock(kz.digitaluniversity.eda.Outbox.class));

    @Test
    void savesAnAllowedStatusThroughTheMockedOutboundRepository() {
        Enrollment enrollment = enrollment();
        when(repository.findForUpdate(3L)).thenReturn(Optional.of(enrollment));
        when(repository.save(enrollment)).thenReturn(enrollment);

        assertSame(enrollment, service.changeStatus(3L, EnrollmentStatus.STUDYING));
        assertEquals(EnrollmentStatus.STUDYING, enrollment.getStatus());
        verify(repository).save(enrollment);
    }

    @Test
    void forbiddenTransitionDoesNotModifyOrSaveTheEnrollment() {
        Enrollment enrollment = enrollment();
        when(repository.findForUpdate(3L)).thenReturn(Optional.of(enrollment));

        assertThrows(IllegalStateException.class,
                () -> service.changeStatus(3L, EnrollmentStatus.COMPLETED));
        assertEquals(EnrollmentStatus.ENROLLED, enrollment.getStatus());
        verify(repository, never()).save(any(Enrollment.class));
    }

    private Enrollment enrollment() {
        return Enrollment.builder()
                .id(3L)
                .user(User.builder().id(1L).userType(UserType.STUDENT).build())
                .course(Course.builder().id(2L).build())
                .build();
    }
}
