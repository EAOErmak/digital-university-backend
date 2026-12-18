package kz.digitaluniversity.notification;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
@RestController
public class ReadController {
 private final JdbcTemplate db;
 public ReadController(JdbcTemplate db) { this.db=db; }
 @GetMapping("/notifications")
 public List<Map<String,Object>> records(@RequestParam long enrollmentId) {
  return db.queryForList("SELECT * FROM notifications WHERE enrollment_id=?",enrollmentId);
 }
}
