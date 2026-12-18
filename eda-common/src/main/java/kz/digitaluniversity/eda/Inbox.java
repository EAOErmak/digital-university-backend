package kz.digitaluniversity.eda;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

public class Inbox {
    private final JdbcTemplate db;
    public Inbox(JdbcTemplate db) { this.db = db; }
    /** Must share the listener's transaction so failures roll back both receipt and effects. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean first(UniversityEvent event) {
        return db.update("INSERT INTO inbox(event_id) VALUES (?) ON CONFLICT DO NOTHING", event.eventId()) == 1;
    }
}
