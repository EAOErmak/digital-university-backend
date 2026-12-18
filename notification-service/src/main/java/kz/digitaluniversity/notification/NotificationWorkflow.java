package kz.digitaluniversity.notification;
import kz.digitaluniversity.eda.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
public class NotificationWorkflow {
 private final JdbcTemplate db; private final Inbox inbox;
 public NotificationWorkflow(JdbcTemplate db, Inbox inbox) { this.db=db; this.inbox=inbox; }
 @KafkaListener(topics={UniversityEvent.ENROLLMENTS,UniversityEvent.LEARNING})
 @Transactional
 public void consume(String json, @org.springframework.messaging.handler.annotation.Header(org.springframework.kafka.support.KafkaHeaders.RECEIVED_TOPIC) String topic) {
  var e=UniversityEvent.parse(json);
  e.requireTopic(topic);
  String message=switch(e.eventType()) {
   case "EnrollmentCreated" -> "You are enrolled in course "+e.courseId()+". Your learning plan is being prepared.";
   case "EnrollmentStatusChanged" -> "Enrollment status: "+e.status();
   case "LearningCompleted" -> "Congratulations on completing course "+e.courseId()+". Your certificate is being prepared.";
   default -> throw new IllegalArgumentException("Unknown notification event type");
  };
  if (!inbox.first(e)) return;
  db.update("INSERT INTO notifications(event_id,enrollment_id,user_id,message) VALUES (?,?,?,?)",
   e.eventId(),e.enrollmentId(),e.userId(),message);
 }
}
