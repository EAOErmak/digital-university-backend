package kz.digitaluniversity.learning;

import kz.digitaluniversity.eda.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LearningWorkflow {
    private final Inbox inbox;
    private final Outbox outbox;
    private final EnrollmentProjection plans;
    public LearningWorkflow(JdbcTemplate db, Inbox inbox, Outbox outbox) {
        this.inbox = inbox;
        this.outbox = outbox;
        this.plans = new EnrollmentProjection(db, "learning_plans");
    }
    @KafkaListener(topics = UniversityEvent.ENROLLMENTS)
    @Transactional
    public void consume(String json) {
        var e = UniversityEvent.parse(json);
        e.requireTopic(UniversityEvent.ENROLLMENTS);
        if (!inbox.first(e)) return;
        if (plans.apply(e) && e.status().equals("COMPLETED")) {
            outbox.append(UniversityEvent.LEARNING, UniversityEvent.create("LearningCompleted",
                    e.enrollmentId(), e.userId(), e.courseId(), e.status()));
        }
    }
}
