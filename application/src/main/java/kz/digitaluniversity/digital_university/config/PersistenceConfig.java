package kz.digitaluniversity.digital_university.config;

import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@Configuration
@EntityScan("kz.digitaluniversity.digital_university")
@EnableJpaRepositories("kz.digitaluniversity.digital_university")
public class PersistenceConfig {}
