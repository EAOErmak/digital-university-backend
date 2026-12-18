package kz.digitaluniversity.eda;

import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.Admin;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;

public class KafkaReadiness implements HealthIndicator {
    private final Admin admin;
    private final ObjectProvider<KafkaListenerEndpointRegistry> listeners;
    public KafkaReadiness(Admin admin, ObjectProvider<KafkaListenerEndpointRegistry> listeners) {
        this.admin = admin;
        this.listeners = listeners;
    }
    @Override public Health health() {
        try {
            if (admin.describeCluster().nodes().get(2, TimeUnit.SECONDS).isEmpty())
                return Health.down().withDetail("reason", "No Kafka brokers").build();
            var registry = listeners.getIfAvailable();
            if (registry != null) {
                for (var listener : registry.getListenerContainers()) {
                    if (!listener.isRunning() || listener.getAssignedPartitions() == null
                            || listener.getAssignedPartitions().isEmpty())
                        return Health.down().withDetail("reason", "Consumer not assigned: " + listener.getListenerId()).build();
                }
            }
            return Health.up().build();
        } catch (Exception ex) {
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            return Health.down().withDetail("reason", "Kafka unavailable").build();
        }
    }
}
