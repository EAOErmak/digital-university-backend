package kz.digitaluniversity.eda;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class UniversityEventTest {
    String valid() { return UniversityEvent.create("LearningCompleted",1,2,3,"COMPLETED").json(); }
    @Test void validEventRoundTrips() { assertEquals(2,UniversityEvent.parse(valid()).userId()); }
    @Test void missingStudentRejected() { assertThrows(InvalidEventException.class,()->UniversityEvent.parse(valid().replace("\"userId\":2,",""))); }
    @Test void missingCourseRejected() { assertThrows(InvalidEventException.class,()->UniversityEvent.parse(valid().replace("\"courseId\":3,",""))); }
    @Test void nullPayloadRejected() { assertThrows(InvalidEventException.class,()->UniversityEvent.parse("null")); }
    @Test void malformedJsonRejected() { assertThrows(InvalidEventException.class,()->UniversityEvent.parse("broken")); }
    @Test void unknownSchemaRejected() { assertThrows(InvalidEventException.class,()->UniversityEvent.parse(valid().replace("\"schemaVersion\":1","\"schemaVersion\":99"))); }
    @Test void wrongTopicRejected() { assertThrows(InvalidEventException.class,()->UniversityEvent.parse(valid()).requireTopic(UniversityEvent.ENROLLMENTS)); }
    @Test void invalidStatusRejected() { assertThrows(InvalidEventException.class,()->UniversityEvent.parse(valid().replace("COMPLETED","FAILED"))); }
    @Test void fractionalStudentRejected() { assertThrows(InvalidEventException.class,()->UniversityEvent.parse(valid().replace("\"userId\":2", "\"userId\":2.5"))); }
    @Test void stringStudentRejected() { assertThrows(InvalidEventException.class,()->UniversityEvent.parse(valid().replace("\"userId\":2", "\"userId\":\"2\""))); }
}
