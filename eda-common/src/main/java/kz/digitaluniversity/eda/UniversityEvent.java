package kz.digitaluniversity.eda;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;

public record UniversityEvent(String eventId, int schemaVersion, String eventType,
        String occurredAt, long enrollmentId, long userId, long courseId, String status,
        String correlationId) {
    // Source compatibility for existing producers; old wire records omit correlationId.
    public UniversityEvent(String eventId, int schemaVersion, String eventType, String occurredAt,
            long enrollmentId, long userId, long courseId, String status) {
        this(eventId, schemaVersion, eventType, occurredAt, enrollmentId, userId, courseId, status, null);
    }
    public static final String ENROLLMENTS = "university.enrollment.v1";
    public static final String LEARNING = "university.learning.v1";
    private static final JsonMapper JSON = JsonMapper.builder()
            // Additive metadata may evolve independently; required business fields remain strict.
            .disable(tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .disable(tools.jackson.databind.DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .disable(tools.jackson.databind.MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .withCoercionConfig(tools.jackson.databind.type.LogicalType.Textual, cfg -> cfg
                    .setCoercion(tools.jackson.databind.cfg.CoercionInputShape.Integer, tools.jackson.databind.cfg.CoercionAction.Fail)
                    .setCoercion(tools.jackson.databind.cfg.CoercionInputShape.Float, tools.jackson.databind.cfg.CoercionAction.Fail)
                    .setCoercion(tools.jackson.databind.cfg.CoercionInputShape.Boolean, tools.jackson.databind.cfg.CoercionAction.Fail))
            .build();

    public static UniversityEvent create(String type, long enrollment, long user, long course, String status) {
        return new UniversityEvent(UUID.randomUUID().toString(), 1, type,
                Instant.now().toString(), enrollment, user, course, status);
    }
    public String json() { return JSON.writeValueAsString(this); }
    public static UniversityEvent parse(String json) {
        try {
            UniversityEvent e = JSON.readValue(json, UniversityEvent.class);
            if (e == null || e.schemaVersion != 1 || e.eventId == null || e.eventType == null
                    || e.occurredAt == null || e.status == null || e.enrollmentId <= 0
                    || e.userId <= 0 || e.courseId <= 0) {
                throw new InvalidEventException("Missing or invalid required event fields");
            }
            if (!UUID.fromString(e.eventId).toString().equals(e.eventId)) {
                throw new InvalidEventException("Event ID must be a canonical UUID");
            }
            Instant.parse(e.occurredAt);
            if (e.correlationId != null && (e.correlationId.isBlank() || e.correlationId.length() > 128))
                throw new InvalidEventException("correlationId must be a nonblank string of at most 128 characters");
            boolean valid = switch (e.eventType) {
                case "EnrollmentCreated" -> e.status.equals("ENROLLED");
                case "EnrollmentStatusChanged" -> Set.of("STUDYING", "COMPLETED", "FAILED").contains(e.status);
                case "LearningCompleted" -> e.status.equals("COMPLETED");
                default -> false;
            };
            if (!valid) throw new InvalidEventException("Invalid event type/status combination");
            return e;
        } catch (InvalidEventException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new InvalidEventException("Malformed university event", ex);
        }
    }
    public void requireTopic(String topic) {
        String expected = eventType.equals("LearningCompleted") ? LEARNING : ENROLLMENTS;
        if (!expected.equals(topic)) throw new InvalidEventException("Event type does not belong to this topic");
    }
}
