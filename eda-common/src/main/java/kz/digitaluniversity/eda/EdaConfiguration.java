package kz.digitaluniversity.eda;

import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
@EnableScheduling
public class EdaConfiguration {
    @Bean Outbox outbox(JdbcTemplate db, KafkaTemplate<String, String> kafka) { return new Outbox(db, kafka); }
    @Bean Inbox inbox(JdbcTemplate db) { return new Inbox(db); }
    @Bean KafkaAdmin.NewTopics universityTopics() {
        return new KafkaAdmin.NewTopics(
                TopicBuilder.name(UniversityEvent.ENROLLMENTS).partitions(1).replicas(1).build(),
                TopicBuilder.name(UniversityEvent.LEARNING).partitions(1).replicas(1).build(),
                TopicBuilder.name(UniversityEvent.ENROLLMENTS + ".DLT").partitions(1).replicas(1).build(),
                TopicBuilder.name(UniversityEvent.LEARNING + ".DLT").partitions(1).replicas(1).build());
    }
    @Bean DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafka) {
        var recoverer = new DeadLetterPublishingRecoverer(kafka,
                (record, exception) -> new TopicPartition(record.topic() + ".DLT", record.partition()));
        recoverer.setFailIfSendResultIsError(true);
        var handler = new DefaultErrorHandler((record, exception) -> {
            LoggerFactory.getLogger(EdaConfiguration.class).warn(
                    "Dead-lettering topic={} partition={} offset={} key={} reason={}",
                    record.topic(), record.partition(), record.offset(), record.key(), exception.getMessage());
            recoverer.accept(record, exception);
        }, new FixedBackOff(1000L, 3L));
        handler.addNotRetryableExceptions(InvalidEventException.class);
        handler.setBackOffFunction((record, exception) -> RetryPolicy.forFailure(exception));
        return handler;
    }
    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(name = "eda.readiness.enabled", matchIfMissing = true)
    Admin readinessAdmin(KafkaAdmin admin) { return Admin.create(admin.getConfigurationProperties()); }

    @Bean
    @ConditionalOnProperty(name = "eda.readiness.enabled", matchIfMissing = true)
    HealthIndicator kafkaReadinessHealthIndicator(Admin admin, ObjectProvider<KafkaListenerEndpointRegistry> listeners) {
        return new KafkaReadiness(admin, listeners);
    }
}
