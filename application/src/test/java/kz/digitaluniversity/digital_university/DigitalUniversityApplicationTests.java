package kz.digitaluniversity.digital_university;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(
        classes = kz.digitaluniversity.digital_university.config.DigitalUniversityApplication.class,
        properties = "spring.config.import=")
@ActiveProfiles({"dev", "test"})
class DigitalUniversityApplicationTests {

    @Test
    void contextLoads() {}
}
