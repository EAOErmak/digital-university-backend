package kz.digitaluniversity.digital_university.config;
import kz.digitaluniversity.eda.EdaConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
@Configuration
@Import(EdaConfiguration.class)
public class EventConfiguration {}
