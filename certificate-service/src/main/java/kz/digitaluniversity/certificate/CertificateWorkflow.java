package kz.digitaluniversity.certificate;

import java.util.UUID;
import kz.digitaluniversity.eda.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CertificateWorkflow {
    private final JdbcTemplate db;
    private final Inbox inbox;
    private final EnrollmentProjection enrollments;
    public CertificateWorkflow(JdbcTemplate db, Inbox inbox) {
        this.db = db;
        this.inbox = inbox;
        this.enrollments = new EnrollmentProjection(db, "enrollment_registry");
    }
    // Separate containers prevent a pending completion from blocking its prerequisite topic.
    @KafkaListener(id = "certificate-enrollments", topics = UniversityEvent.ENROLLMENTS,
            groupId = "certificate-enrollment-registry-v1")
    @Transactional
    public void consumeEnrollment(String json) {
        var e = UniversityEvent.parse(json);
        e.requireTopic(UniversityEvent.ENROLLMENTS);
        if (inbox.first(e)) enrollments.apply(e);
    }
    @KafkaListener(id = "certificate-completions", topics = UniversityEvent.LEARNING,
            groupId = "${spring.kafka.consumer.group-id}")
    @Transactional
    public void consume(String json) {
        var e = UniversityEvent.parse(json);
        e.requireTopic(UniversityEvent.LEARNING);
        if (!inbox.first(e)) return;
        var row = enrollments.get(e.enrollmentId());
        enrollments.verifyIdentity(e, row);
        if (row.status().equals("FAILED")) throw new InvalidEventException("Failed enrollment cannot earn a certificate");
        if (!row.status().equals("COMPLETED"))
            throw new PrerequisiteNotReadyException("Waiting for Academic completion: " + e.enrollmentId());
        db.update("INSERT INTO certificates(certificate_id,enrollment_id,user_id,course_id) VALUES (?,?,?,?) ON CONFLICT(enrollment_id) DO NOTHING",
                UUID.randomUUID().toString(), e.enrollmentId(), row.userId(), row.courseId());
    }
}
