package kz.digitaluniversity.digital_university.enrollment.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import kz.digitaluniversity.digital_university.course.entity.Course;
import kz.digitaluniversity.digital_university.course.repository.CourseRepository;
import kz.digitaluniversity.digital_university.enrollment.config.EnrollmentConfiguration;
import kz.digitaluniversity.digital_university.enrollment.domain.*;
import kz.digitaluniversity.digital_university.enrollment.persistence.*;
import kz.digitaluniversity.digital_university.user.entity.User;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;

import org.junit.jupiter.api.Test;

import java.util.*;

class EnrollmentServiceTest {
    final EnrollmentRepository rows = mock(EnrollmentRepository.class);
    final EnrollmentApproval approval = mock(EnrollmentApproval.class);
    final EnrollmentService service =
            new EnrollmentService(
                    rows,
                    mock(UserRepository.class),
                    mock(CourseRepository.class),
                    new EnrollmentConfiguration().enrollmentRule(),
                    approval);
    final UUID id = UUID.randomUUID();

    Enrollment row() {
        return Enrollment.builder()
                .id(id)
                .businessKey("1:2")
                .user(User.builder().id(1L).build())
                .course(Course.builder().id(2L).build())
                .build();
    }

    @Test
    void changesStatusOnlyAfterRequiredApproval() {
        var row = row();
        when(rows.findForUpdate(id)).thenReturn(Optional.of(row));
        when(rows.saveAndFlush(row)).thenReturn(row);
        assertEquals(EnrollmentStatus.STUDYING, service.start(id, "teacher").status());
        var order = inOrder(approval, rows);
        order.verify(approval)
                .approve(new EnrollmentId(id.toString()), EnrollmentStatus.STUDYING, "teacher");
        order.verify(rows).saveAndFlush(row);
    }

    @Test
    void forbiddenTransitionNeverCallsDownstreamOrSaves() {
        var row = row();
        when(rows.findForUpdate(id)).thenReturn(Optional.of(row));
        assertThrows(
                IllegalStateException.class,
                () -> service.changeStatus(id, EnrollmentStatus.COMPLETED, "teacher"));
        assertEquals(EnrollmentStatus.ENROLLED, row.getStatus());
        verifyNoInteractions(approval);
        verify(rows, never()).saveAndFlush(any());
    }

    @Test
    void downstreamFailureLeavesStatusAndDoesNotRetry() {
        var row = row();
        when(rows.findForUpdate(id)).thenReturn(Optional.of(row));
        doThrow(new DownstreamUnavailable()).when(approval).approve(any(), any(), any());
        assertThrows(DownstreamUnavailable.class, () -> service.start(id, "teacher"));
        assertEquals(EnrollmentStatus.ENROLLED, row.getStatus());
        verify(approval, times(1)).approve(any(), any(), any());
        verify(rows, never()).saveAndFlush(any());
    }
}
