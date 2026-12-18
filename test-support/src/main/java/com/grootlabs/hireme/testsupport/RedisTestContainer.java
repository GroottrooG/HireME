package com.grootlabs.hireme.testsupport;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;

/** Add {@code @Import(RedisTestContainer.class)} to a Spring Boot test to give it a real Redis. */
@TestConfiguration(proxyBeanMethods = false)
public class RedisTestContainer {

    // Static, so every test in the module's run shares one container. Testcontainers removes it afterwards.
    private static final GenericContainer<?> CONTAINER =
            new GenericContainer<>("redis:7.4-alpine").withExposedPorts(6379);

    // No destroy method: closing one Spring context must not stop a container that others still use.
    @Bean(destroyMethod = "")
    @ServiceConnection(name = "redis")
    GenericContainer<?> redisContainer() {
        return CONTAINER;
    }
}
