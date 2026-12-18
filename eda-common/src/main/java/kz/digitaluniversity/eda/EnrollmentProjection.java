package kz.digitaluniversity.eda;

import org.springframework.jdbc.core.JdbcTemplate;

/** A service-owned projection built exclusively from the Academic enrollment stream. */
public class EnrollmentProjection {
    private final JdbcTemplate db;
    private final String table;
    public record Snapshot(long userId, long courseId, String status) {}

    public EnrollmentProjection(JdbcTemplate db, String table) {
        if (!table.equals("learning_plans") && !table.equals("enrollment_registry"))
            throw new IllegalArgumentException("Unsupported local projection table");
        this.db = db;
        this.table = table;
    }
    public Snapshot get(long id) {
        var rows = db.query("SELECT user_id,course_id,status FROM " + table + " WHERE enrollment_id=? FOR UPDATE",
                (rs, n) -> new Snapshot(rs.getLong(1), rs.getLong(2), rs.getString(3)), id);
        if (rows.isEmpty()) throw new PrerequisiteNotReadyException("Enrollment projection not available: " + id);
        return rows.getFirst();
    }
    public void verifyIdentity(UniversityEvent e, Snapshot row) {
        if (row.userId != e.userId() || row.courseId != e.courseId())
            throw new InvalidEventException("Enrollment student/course identity mismatch: " + e.enrollmentId());
    }
    /** Return true only when a new status was applied, not for semantic repeats. */
    public boolean apply(UniversityEvent e) {
        e.requireTopic(UniversityEvent.ENROLLMENTS);
        if (e.eventType().equals("EnrollmentCreated")) {
            db.update("INSERT INTO " + table + "(enrollment_id,user_id,course_id,status) VALUES (?,?,?,?) ON CONFLICT DO NOTHING",
                    e.enrollmentId(), e.userId(), e.courseId(), e.status());
            verifyIdentity(e, get(e.enrollmentId()));
            return false;
        }
        Snapshot row = get(e.enrollmentId());
        verifyIdentity(e, row);
        if (row.status.equals(e.status())) return false;
        boolean valid = row.status.equals("ENROLLED") && e.status().equals("STUDYING")
                || row.status.equals("STUDYING") && (e.status().equals("COMPLETED") || e.status().equals("FAILED"));
        if (!valid) throw new InvalidEventException("Invalid projection transition: " + row.status + " -> " + e.status());
        db.update("UPDATE " + table + " SET status=?,updated_at=CURRENT_TIMESTAMP WHERE enrollment_id=?",
                e.status(), e.enrollmentId());
        return true;
    }
}
