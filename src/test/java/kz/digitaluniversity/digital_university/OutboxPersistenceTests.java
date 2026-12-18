package kz.digitaluniversity.digital_university;
import kz.digitaluniversity.eda.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(properties="spring.config.import=")
@ActiveProfiles("test")
class OutboxPersistenceTests {
 @Autowired JdbcTemplate db; @Autowired Outbox outbox; @Autowired Inbox inbox;
 @Autowired PlatformTransactionManager manager;
 @Test void rollbackRemovesBothBusinessChangeAndEvent() {
  var event=UniversityEvent.create("EnrollmentCreated",99,98,97,"ENROLLED");
  var tx=new TransactionTemplate(manager);
  tx.executeWithoutResult(s->{
   db.update("INSERT INTO users(name,email,user_type) VALUES ('Rollback',?,'STUDENT')",event.eventId()+"@test.invalid");
   outbox.append(UniversityEvent.ENROLLMENTS,event);
   assertEquals(1,db.queryForObject("SELECT count(*) FROM outbox WHERE event_id=?",Integer.class,event.eventId()));
   s.setRollbackOnly();
  });
  assertEquals(0,db.queryForObject("SELECT count(*) FROM outbox WHERE event_id=?",Integer.class,event.eventId()));
  assertEquals(0,db.queryForObject("SELECT count(*) FROM users WHERE email=?",Integer.class,event.eventId()+"@test.invalid"));
 }
 @Test void receiptRollsBackWithFailedBusinessProcessingAndDeduplicatesOnRetry() {
  var event=UniversityEvent.create("EnrollmentCreated",99,98,97,"ENROLLED");
  var tx=new TransactionTemplate(manager);
  tx.executeWithoutResult(s->{assertTrue(inbox.first(event));s.setRollbackOnly();});
  tx.executeWithoutResult(s->{assertTrue(inbox.first(event));assertFalse(inbox.first(event));s.setRollbackOnly();});
 }
}
