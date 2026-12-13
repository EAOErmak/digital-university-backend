package kz.digitaluniversity.digital_university.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication(scanBasePackages = "kz.digitaluniversity.digital_university")
@ConfigurationPropertiesScan("kz.digitaluniversity.digital_university.config")
public class DigitalUniversityApplication {
    public static void main(String[] args) {
        SpringApplication.run(DigitalUniversityApplication.class, args);
    }
}
