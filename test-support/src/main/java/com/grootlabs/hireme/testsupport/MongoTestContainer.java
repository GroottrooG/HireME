package com.grootlabs.hireme.testsupport;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.mongodb.MongoDBContainer;

/** Add {@code @Import(MongoTestContainer.class)} to a Spring Boot test to give it a real MongoDB. */
@TestConfiguration(proxyBeanMethods = false)
public class MongoTestContainer {

    // Static, so every test in the module's run shares one container. Testcontainers removes it afterwards.
    private static final MongoDBContainer CONTAINER = new MongoDBContainer("mongo:7.0");

    // No destroy method: closing one Spring context must not stop a container that others still use.
    @Bean(destroyMethod = "")
    @ServiceConnection
    MongoDBContainer mongoContainer() {
        return CONTAINER;
    }
}
