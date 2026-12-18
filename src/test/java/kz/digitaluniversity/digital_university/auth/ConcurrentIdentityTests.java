package kz.digitaluniversity.digital_university.auth;

import java.net.URI;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties="spring.config.import=")
@ActiveProfiles("test")
class ConcurrentIdentityTests {
    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    HttpResponse<String> request(String path,String email,String password) throws Exception {
        String body="{\"name\":\"Identity test\",\"email\":\""+email+"\",\"password\":\""+password+"\"}";
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://localhost:"+port+path))
                .header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    @Test void concurrentCanonicalEmailClaimsHaveOneWinnerAndAReal409() throws Exception {
        String email="claim-"+UUID.randomUUID()+"@example.test";
        try(var pool=Executors.newFixedThreadPool(2)) {
            var start=new CountDownLatch(1);
            var a=pool.submit(()->{start.await();return request("/auth/register",email,"ValidPassword123!");});
            var b=pool.submit(()->{start.await();return request("/auth/register",email.toUpperCase(Locale.ROOT),"ValidPassword123!");});
            start.countDown();
            var responses=List.of(a.get(30,TimeUnit.SECONDS),b.get(30,TimeUnit.SECONDS));
            assertEquals(List.of(201,409),responses.stream().map(HttpResponse::statusCode).sorted().toList());
            assertTrue(responses.stream().filter(r->r.statusCode()==409).findFirst().orElseThrow().body().contains("Email is already registered"));
            assertEquals(1,db.queryForObject("SELECT count(*) FROM users WHERE lower(email)=?",Integer.class,email));
        } finally {db.update("DELETE FROM users WHERE lower(email)=?",email);}
    }
    @Test void existingEmailIsConflictRatherThanUnauthenticatedErrorRedispatch() throws Exception {
        String email="duplicate-"+UUID.randomUUID()+"@example.test";
        try {
            assertEquals(201,request("/auth/register",email,"ValidPassword123!").statusCode());
            var response=request("/auth/register",email,"ValidPassword123!");
            assertEquals(409,response.statusCode());assertTrue(response.body().contains("Email is already registered"));
        } finally {db.update("DELETE FROM users WHERE email=?",email);}
    }
    @Test void invalidLoginRemains401WithControlledJson() throws Exception {
        var response=request("/auth/login","absent-"+UUID.randomUUID()+"@example.test","ValidPassword123!");
        assertEquals(401,response.statusCode());assertTrue(response.body().contains("Invalid email or password"));
    }
}
