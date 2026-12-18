package com.grootlabs.hireme.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.Refresh;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.NewTopic;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.utils.KafkaTestUtils;

/** Proves that each container starts and that Spring Boot's own clients can talk to it. */
@SpringBootTest(
        properties = {"spring.testcontainers.beans.startup=parallel", "spring.kafka.consumer.auto-offset-reset=earliest"
        })
@Import({KafkaTestContainer.class, MongoTestContainer.class, ElasticsearchTestContainer.class, RedisTestContainer.class
})
class ContainersSmokeTest {

    @Configuration
    @EnableAutoConfiguration
    static class TestApplication {}

    // Unique names, so tests sharing a container never see each other's data.
    private final String name = "smoke-" + UUID.randomUUID();

    @Test
    void kafkaDeliversAMessage(
            @Autowired KafkaAdmin admin,
            @Autowired KafkaTemplate<String, String> producer,
            @Autowired ConsumerFactory<String, String> consumers)
            throws Exception {
        admin.createOrModifyTopics(new NewTopic(name, 1, (short) 1));
        producer.send(name, "key", "hello").get(10, TimeUnit.SECONDS);

        try (var consumer = consumers.createConsumer(name, "")) {
            consumer.subscribe(List.of(name));
            var message = KafkaTestUtils.getSingleRecord(consumer, name, Duration.ofSeconds(20));
            assertThat(message.key()).isEqualTo("key");
            assertThat(message.value()).isEqualTo("hello");
        }
    }

    @Test
    void mongoStoresADocument(@Autowired MongoTemplate mongo) {
        mongo.insert(new Document("_id", "1").append("title", "Java Developer"), name);

        assertThat(mongo.findById("1", Document.class, name)).containsEntry("title", "Java Developer");
    }

    @Test
    void elasticsearchFindsADocument(@Autowired ElasticsearchClient elasticsearch) throws IOException {
        elasticsearch.index(request -> request.index(name)
                .id("1")
                .document(Map.of("title", "Senior Java Developer"))
                .refresh(Refresh.True));

        var hits = elasticsearch
                .search(
                        request -> request.index(name)
                                .query(query -> query.match(
                                        match -> match.field("title").query("java"))),
                        Map.class)
                .hits()
                .hits();

        assertThat(hits).singleElement().satisfies(hit -> assertThat(hit.id()).isEqualTo("1"));
    }

    @Test
    void redisStoresAKey(@Autowired StringRedisTemplate redis) {
        redis.opsForValue().set(name, "hello");

        assertThat(redis.opsForValue().get(name)).isEqualTo("broken on purpose");
    }
}
