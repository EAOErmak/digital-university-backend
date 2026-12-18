package kz.digitaluniversity.learning;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
@RestController
public class ReadController {
 private final JdbcTemplate db;
 public ReadController(JdbcTemplate db) { this.db=db; }
 @GetMapping("/learning-plans")
 public List<Map<String,Object>> records(@RequestParam long enrollmentId) {
  return db.queryForList("SELECT * FROM learning_plans WHERE enrollment_id=?",enrollmentId);
 }
}
