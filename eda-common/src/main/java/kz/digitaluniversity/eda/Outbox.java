package kz.digitaluniversity.eda;

import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Database state + event are committed together; relay is at-least-once. */
public class Outbox {
    private static final Logger LOG = LoggerFactory.getLogger(Outbox.class);
    private final JdbcTemplate db;
    private final KafkaTemplate<String, String> kafka;
    public Outbox(JdbcTemplate db, KafkaTemplate<String, String> kafka) { this.db = db; this.kafka = kafka; }

    @Transactional(propagation = Propagation.MANDATORY)
    public void append(String topic, UniversityEvent event) {
        db.update("INSERT INTO outbox(event_id, topic, event_key, payload) VALUES (?, ?, ?, ?)",
                event.eventId(), topic, Long.toString(event.enrollmentId()), event.json());
    }

    @Scheduled(fixedDelayString = "${eda.outbox-delay-ms:1000}", initialDelayString = "${eda.outbox-initial-delay-ms:0}")
    @Transactional
    public void relay() throws Exception {
        var rows = db.queryForList("SELECT * FROM outbox WHERE published_at IS NULL ORDER BY sequence_id LIMIT 50 FOR UPDATE SKIP LOCKED");
        for (var row : rows) {
            kafka.send((String) row.get("topic"), (String) row.get("event_key"),
                    (String) row.get("payload")).get(15, TimeUnit.SECONDS);
            db.update("UPDATE outbox SET published_at = CURRENT_TIMESTAMP WHERE event_id = ?", row.get("event_id"));
            LOG.info("Published event {} to {}", row.get("event_id"), row.get("topic"));
        }
    }
}
