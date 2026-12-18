package kz.digitaluniversity.learning;
import java.util.List;
import kz.digitaluniversity.eda.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class LearningWorkflowTest {
    final JdbcTemplate db=mock(JdbcTemplate.class);
    final Inbox inbox=mock(Inbox.class);
    final Outbox outbox=mock(Outbox.class);
    final LearningWorkflow flow=new LearningWorkflow(db,inbox,outbox);
    void snapshot(long user, long course, String status) {
        doReturn(List.of(new EnrollmentProjection.Snapshot(user,course,status)))
                .when(db).query(anyString(),any(RowMapper.class),eq(1L));
    }
    @Test void completionPublishesOnlyAfterAValidLearningTransition() {
        var e=UniversityEvent.create("EnrollmentStatusChanged",1,2,3,"COMPLETED");
        when(inbox.first(e)).thenReturn(true); snapshot(2,3,"STUDYING"); flow.consume(e.json());
        verify(db).update(contains("UPDATE learning_plans"),eq("COMPLETED"),eq(1L));
        verify(outbox).append(eq(UniversityEvent.LEARNING),argThat(x->x.eventType().equals("LearningCompleted")&&x.enrollmentId()==1));
    }
    @Test void failedCourseDoesNotPublishCompletion() {
        var e=UniversityEvent.create("EnrollmentStatusChanged",1,2,3,"FAILED");
        when(inbox.first(e)).thenReturn(true); snapshot(2,3,"STUDYING"); flow.consume(e.json()); verifyNoInteractions(outbox);
    }
    @Test void duplicateHasNoBusinessEffects() {
        flow.consume(UniversityEvent.create("EnrollmentCreated",1,2,3,"ENROLLED").json()); verifyNoInteractions(db,outbox);
    }
    @Test void skippingStudyFailsBeforeChangingPlanOrPublishing() {
        var e=UniversityEvent.create("EnrollmentStatusChanged",1,2,3,"COMPLETED");
        when(inbox.first(e)).thenReturn(true); snapshot(2,3,"ENROLLED");
        assertThrows(InvalidEventException.class,()->flow.consume(e.json()));
        verify(db,never()).update(anyString(),any(Object[].class)); verifyNoInteractions(outbox);
    }
    @Test void malformedPayloadIsRejected() {
        assertThrows(InvalidEventException.class,()->flow.consume("{broken")); verifyNoInteractions(db,inbox,outbox);
    }
    @Test void wrongStudentCannotCompleteAnExistingPlan() {
        var e=UniversityEvent.create("EnrollmentStatusChanged",1,200,3,"COMPLETED");
        when(inbox.first(e)).thenReturn(true); snapshot(2,3,"STUDYING");
        assertThrows(InvalidEventException.class,()->flow.consume(e.json())); verifyNoInteractions(outbox);
        verify(db,never()).update(anyString(),any(Object[].class));
    }
    @Test void wrongCourseCannotCompleteAnExistingPlan() {
        var e=UniversityEvent.create("EnrollmentStatusChanged",1,2,300,"COMPLETED");
        when(inbox.first(e)).thenReturn(true); snapshot(2,3,"STUDYING");
        assertThrows(InvalidEventException.class,()->flow.consume(e.json())); verifyNoInteractions(outbox);
    }
    @Test void semanticRepeatDoesNotPublishAgain() {
        var e=UniversityEvent.create("EnrollmentStatusChanged",1,2,3,"COMPLETED");
        when(inbox.first(e)).thenReturn(true); snapshot(2,3,"COMPLETED"); flow.consume(e.json()); verifyNoInteractions(outbox);
    }
}
