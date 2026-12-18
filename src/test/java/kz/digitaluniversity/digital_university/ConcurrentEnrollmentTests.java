package kz.digitaluniversity.digital_university;

import java.net.URI;
import java.net.http.*;
import java.sql.Connection;
import java.util.*;
import java.util.concurrent.*;
import javax.sql.DataSource;
import kz.digitaluniversity.digital_university.auth.service.JwtService;
import kz.digitaluniversity.digital_university.user.entity.*;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;
import kz.digitaluniversity.digital_university.course.entity.Course;
import kz.digitaluniversity.digital_university.course.repository.CourseRepository;
import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentStatus;
import kz.digitaluniversity.digital_university.enrollment.entity.Enrollment;
import kz.digitaluniversity.digital_university.enrollment.repository.EnrollmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties="spring.config.import=")
@ActiveProfiles("test")
class ConcurrentEnrollmentTests {
    @Value("${local.server.port}") int port;
    @Autowired UserRepository users;
    @Autowired CourseRepository courses;
    @Autowired EnrollmentRepository enrollments;
    @Autowired JwtService jwt;
    @Autowired JdbcTemplate db;
    @Autowired DataSource dataSource;

    @Test void failedOutboxInsertRollsBackHttpEnrollmentAndReturns500() throws Exception {
        var user=users.save(User.builder().name("Atomicity teacher").email(UUID.randomUUID()+"@test.invalid").userType(UserType.TEACHER).build());
        var course=courses.save(Course.builder().name("Atomicity").description("Real insert failure").build());
        String token=jwt.issue(user).accessToken();
        try {
            db.execute("CREATE OR REPLACE FUNCTION di_test_fail_outbox() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF (NEW.payload::jsonb->>'userId')::bigint="+user.getId()+" THEN RAISE EXCEPTION 'Deliberate test outbox failure'; END IF; RETURN NEW; END $$");
            db.execute("CREATE TRIGGER di_test_fail_outbox BEFORE INSERT ON outbox FOR EACH ROW EXECUTE FUNCTION di_test_fail_outbox()");
            var request=HttpRequest.newBuilder(URI.create("http://localhost:"+port+"/enrollment"))
                    .header("Authorization","Bearer "+token).header("Content-Type","application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"user_id\":"+user.getId()+",\"course_id\":"+course.getId()+"}")).build();
            var response=HttpClient.newHttpClient().send(request,HttpResponse.BodyHandlers.ofString());
            assertEquals(500,response.statusCode());assertTrue(response.body().contains("Enrollment storage operation failed"));
            assertEquals(0,db.queryForObject("SELECT count(*) FROM enrollments WHERE user_id=?",Integer.class,user.getId()));
            assertEquals(0,db.queryForObject("SELECT count(*) FROM outbox WHERE (payload::jsonb->>'userId')::bigint=?",Integer.class,user.getId()));
        } finally {
            db.execute("DROP TRIGGER IF EXISTS di_test_fail_outbox ON outbox");db.execute("DROP FUNCTION IF EXISTS di_test_fail_outbox()");
            courses.deleteById(course.getId());users.deleteById(user.getId());
        }
    }

    @Test void conflictingHttpRequestsCannotBothCommitOrPublish() throws Exception {
        var user=users.save(User.builder().name("Concurrent teacher").email(UUID.randomUUID()+"@test.invalid").userType(UserType.TEACHER).build());
        var course=courses.save(Course.builder().name("Concurrency").description("Real PostgreSQL + HTTP").build());
        var enrollment=enrollments.save(Enrollment.builder().user(user).course(course).status(EnrollmentStatus.STUDYING).build());
        var token=jwt.issue(user).accessToken();
        try (var executor=Executors.newVirtualThreadPerTaskExecutor(); Connection lock=dataSource.getConnection()) {
            lock.setAutoCommit(false);
            try(var statement=lock.prepareStatement("SELECT id FROM enrollments WHERE id=? FOR UPDATE")) {
                statement.setLong(1,enrollment.getId()); statement.executeQuery().close();
            }
            var start=new CountDownLatch(1);
            var requests=new ArrayList<Future<Integer>>();
            for(String status:List.of("COMPLETED","FAILED")) {
                requests.add(executor.submit(()->{
                    start.await();
                    var request=HttpRequest.newBuilder(URI.create("http://localhost:"+port+"/enrollment/"+enrollment.getId()+"/status?status="+status))
                            .header("Authorization","Bearer "+token).method("PATCH",HttpRequest.BodyPublishers.noBody()).build();
                    return HttpClient.newHttpClient().send(request,HttpResponse.BodyHandlers.ofString()).statusCode();
                }));
            }
            start.countDown();
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
            while(System.nanoTime()<deadline && db.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE datname=current_database() AND wait_event_type='Lock' AND query LIKE '%enrollments%'",Integer.class)<2) Thread.sleep(25);
            lock.commit();
            var statuses=new ArrayList<Integer>();
            for(var request:requests) statuses.add(request.get(20,TimeUnit.SECONDS));
            Collections.sort(statuses); assertEquals(List.of(200,409),statuses);
            assertEquals(1,db.queryForObject("SELECT count(*) FROM outbox WHERE event_key=?",Integer.class,enrollment.getId().toString()));
            String current=db.queryForObject("SELECT status FROM enrollments WHERE id=?",String.class,enrollment.getId());
            assertEquals(current,db.queryForObject("SELECT payload::json->>'status' FROM outbox WHERE event_key=?",String.class,enrollment.getId().toString()));
        } finally {
            db.update("DELETE FROM outbox WHERE event_key=?",enrollment.getId().toString());
            enrollments.deleteById(enrollment.getId()); courses.deleteById(course.getId()); users.deleteById(user.getId());
        }
    }
}
