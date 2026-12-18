package com.grootlabs.hireme.testsupport;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.kafka.ConfluentKafkaContainer;

/** Add {@code @Import(KafkaTestContainer.class)} to a Spring Boot test to give it a real Kafka broker. */
@TestConfiguration(proxyBeanMethods = false)
public class KafkaTestContainer {

    // Static, so every test in the module's run shares one container. Testcontainers removes it afterwards.
    private static final ConfluentKafkaContainer CONTAINER =
            new ConfluentKafkaContainer("confluentinc/cp-kafka:7.8.0").withEnv("KAFKA_HEAP_OPTS", "-Xms256m -Xmx512m");

    // No destroy method: closing one Spring context must not stop a container that others still use.
    @Bean(destroyMethod = "")
    @ServiceConnection
    ConfluentKafkaContainer kafkaContainer() {
        return CONTAINER;
    }
}
