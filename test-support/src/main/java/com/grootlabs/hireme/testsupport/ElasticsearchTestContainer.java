package com.grootlabs.hireme.testsupport;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.elasticsearch.ElasticsearchContainer;

/** Add {@code @Import(ElasticsearchTestContainer.class)} to a Spring Boot test to give it a real Elasticsearch. */
@TestConfiguration(proxyBeanMethods = false)
public class ElasticsearchTestContainer {

    // Static, so every test in the module's run shares one container. Testcontainers removes it afterwards.
    private static final ElasticsearchContainer CONTAINER = new ElasticsearchContainer(
                    "docker.elastic.co/elasticsearch/elasticsearch:9.5.6")
            .withEnv("xpack.security.enabled", "false")
            .withEnv("cluster.routing.allocation.disk.threshold_enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms512m -Xmx512m");

    // No destroy method: closing one Spring context must not stop a container that others still use.
    @Bean(destroyMethod = "")
    @ServiceConnection
    ElasticsearchContainer elasticsearchContainer() {
        return CONTAINER;
    }
}
