package kz.digitaluniversity.certificate;
import java.util.List;
import kz.digitaluniversity.eda.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class CertificateWorkflowTest {
    final JdbcTemplate db=mock(JdbcTemplate.class); final Inbox inbox=mock(Inbox.class);
    final CertificateWorkflow flow=new CertificateWorkflow(db,inbox);
    void snapshot(long user,long course,String status) {
        doReturn(List.of(new EnrollmentProjection.Snapshot(user,course,status)))
                .when(db).query(anyString(),any(RowMapper.class),eq(1L));
    }
    UniversityEvent event(long user,long course) {
        var e=UniversityEvent.create("LearningCompleted",1,user,course,"COMPLETED");
        when(inbox.first(e)).thenReturn(true);return e;
    }
    @Test void onlySuccessfulCompletionIssuesCertificate() {
        var e=event(2,3);snapshot(2,3,"COMPLETED");flow.consume(e.json());
        verify(db).update(contains("INSERT INTO certificates"),anyString(),eq(1L),eq(2L),eq(3L));
    }
    @Test void duplicateCompletionHasNoEffect() {
        flow.consume(UniversityEvent.create("LearningCompleted",1,2,3,"COMPLETED").json());verifyNoInteractions(db);
    }
    @Test void failedLearningCannotEarnCertificate() {
        assertThrows(InvalidEventException.class,()->flow.consume(UniversityEvent.create("LearningCompleted",1,2,3,"FAILED").json()));
        verifyNoInteractions(db,inbox);
    }
    @Test void missingStudentIsRejectedBeforeDatabaseAccess() {
        assertThrows(InvalidEventException.class,()->flow.consume(event(2,3).json().replace("\"userId\":2,","")));
        verifyNoInteractions(db); verify(inbox,never()).first(any());
    }
    @Test void missingCourseIsRejectedBeforeDatabaseAccess() {
        assertThrows(InvalidEventException.class,()->flow.consume(event(2,3).json().replace("\"courseId\":3,","")));
        verifyNoInteractions(db);verify(inbox,never()).first(any());
    }
    @Test void malformedJsonCannotIssueCertificate() {
        assertThrows(InvalidEventException.class,()->flow.consume("{broken"));verifyNoInteractions(db,inbox);
    }
    @Test void inconsistentStudentCannotIssueCertificate() {
        var e=event(200,3);snapshot(2,3,"COMPLETED");assertThrows(InvalidEventException.class,()->flow.consume(e.json()));
        verify(db,never()).update(anyString(),any(Object[].class));
    }
    @Test void inconsistentCourseCannotIssueCertificate() {
        var e=event(2,300);snapshot(2,3,"COMPLETED");assertThrows(InvalidEventException.class,()->flow.consume(e.json()));
        verify(db,never()).update(anyString(),any(Object[].class));
    }
    @Test void completionWaitsForIndependentAcademicProjection() {
        var e=event(2,3);snapshot(2,3,"STUDYING");assertThrows(PrerequisiteNotReadyException.class,()->flow.consume(e.json()));
        verify(db,never()).update(anyString(),any(Object[].class));
    }
    @Test void failedAuthoritativeEnrollmentCannotIssueCertificate() {
        var e=event(2,3);snapshot(2,3,"FAILED");assertThrows(InvalidEventException.class,()->flow.consume(e.json()));
        verify(db,never()).update(anyString(),any(Object[].class));
    }
}
