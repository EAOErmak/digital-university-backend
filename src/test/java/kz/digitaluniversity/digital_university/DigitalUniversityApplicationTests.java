package kz.digitaluniversity.digital_university;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = "spring.config.import=")
@ActiveProfiles("test")
class DigitalUniversityApplicationTests {

	@Test
	void contextLoads() {
	}

}
