package kz.digitaluniversity.eda;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

class EventEvolutionTest {
    // Same eight wire fields and mapper options as the f611e25 reader. Jackson 3's
    // default unknown-field policy is intentionally exercised, not replaced by a mock.
    public record LegacyV1(String eventId, int schemaVersion, String eventType, String occurredAt,
            long enrollmentId, long userId, long courseId, String status) {}
    private final JsonMapper legacy = JsonMapper.builder()
            .disable(tools.jackson.databind.DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .disable(tools.jackson.databind.MapperFeature.ALLOW_COERCION_OF_SCALARS).build();
    private final String oldWire = "{\"eventId\":\"4960303b-1f55-4ebd-9aad-b09fe3dfde3c\",\"schemaVersion\":1,"
            + "\"eventType\":\"LearningCompleted\",\"occurredAt\":\"2026-12-10T00:00:00Z\","
            + "\"enrollmentId\":1,\"userId\":2,\"courseId\":3,\"status\":\"COMPLETED\"}";
    @Test void newReaderAcceptsOldPayloadWithAbsentMetadata() {
        assertNull(UniversityEvent.parse(oldWire).correlationId());
    }
    @Test void oldReaderAcceptsNewPayloadAndPreservesBusinessIdentity() {
        var newer = new UniversityEvent("4960303b-1f55-4ebd-9aad-b09fe3dfde3c",1,"LearningCompleted",
                "2026-12-10T00:00:00Z",1,2,3,"COMPLETED","defense-2026");
        var read = legacy.readValue(newer.json(), LegacyV1.class);
        assertEquals(2, read.userId()); assertEquals(3, read.courseId());
        assertEquals("defense-2026", UniversityEvent.parse(newer.json()).correlationId());
    }
    @Test void unknownMetadataIsIgnoredButRequiredDataIsNotRelaxed() {
        String extended = oldWire.replace("}",",\"futureMetadata\":{\"origin\":\"lab\"}}");
        assertEquals(2, UniversityEvent.parse(extended).userId());
        assertThrows(InvalidEventException.class, () -> UniversityEvent.parse(extended.replace("\"userId\":2,", "")));
    }
    @Test void optionalMetadataCannotHaveTheWrongType() {
        assertThrows(InvalidEventException.class, () -> UniversityEvent.parse(oldWire.replace("}",",\"correlationId\":7}")));
    }
    @Test void emptyOrExcessiveMetadataIsRejected() {
        assertThrows(InvalidEventException.class, () -> UniversityEvent.parse(oldWire.replace("}",",\"correlationId\":\" \"}")));
        assertThrows(InvalidEventException.class, () -> UniversityEvent.parse(oldWire.replace("}",",\"correlationId\":\"" + "x".repeat(129) + "\"}")));
    }
    @Test void utf8BytesRoundTripWithoutChangingIdentity() {
        String json = oldWire.replace("}",",\"correlationId\":\"защита\"}");
        byte[] bytes = json.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        assertEquals("защита", UniversityEvent.parse(new String(bytes, java.nio.charset.StandardCharsets.UTF_8)).correlationId());
    }
}
