package kz.digitaluniversity.notification;
import kz.digitaluniversity.eda.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class NotificationWorkflowTest {
 final JdbcTemplate db=mock(JdbcTemplate.class); final Inbox inbox=mock(Inbox.class);
 final NotificationWorkflow flow=new NotificationWorkflow(db,inbox);
 @Test void enrollmentCreatesPersistedInAppMessage() {
  var e=UniversityEvent.create("EnrollmentCreated",1,2,3,"ENROLLED");
  when(inbox.first(e)).thenReturn(true); flow.consume(e.json(),UniversityEvent.ENROLLMENTS);
  verify(db).update(contains("INSERT INTO notifications"),eq(e.eventId()),eq(1L),eq(2L),contains("enrolled in course 3"));
 }
 @Test void replayDoesNotCreateAnotherMessage() {
  flow.consume(UniversityEvent.create("LearningCompleted",1,2,3,"COMPLETED").json(),UniversityEvent.LEARNING); verifyNoInteractions(db);
 }
 @Test void unknownEventIsRejectedWithoutReceipt() {
  assertThrows(IllegalArgumentException.class,()->flow.consume(UniversityEvent.create("Unknown",1,2,3,"COMPLETED").json(),UniversityEvent.LEARNING));
  verifyNoInteractions(db,inbox);
 }
}
