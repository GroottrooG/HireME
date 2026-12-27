package com.grootlabs.hireme.matcher;

import static com.grootlabs.hireme.matcher.Jobs.job;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.grootlabs.hireme.schemas.JobEvent;
import com.grootlabs.hireme.schemas.JobMatched;
import com.grootlabs.hireme.testsupport.KafkaTestContainer;
import com.grootlabs.hireme.testsupport.MongoTestContainer;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaAdmin.NewTopics;
import org.springframework.kafka.core.KafkaTemplate;

/** The whole path: a new job goes in through a real Kafka, and the matches come out. */
@SpringBootTest(properties = "spring.kafka.listener.auto-startup=true")
@Import({MongoTestContainer.class, KafkaTestContainer.class})
class MatcherFlowTest {

    private static final String JAVA_FAN = "java-fan";
    private static final String GO_FAN = "go-fan";
    private static final String STOPPED = "stopped";
    private static final String ANYTHING = "anything";

    // Kafka keeps milliseconds, and Java's clock can be finer.
    private final Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    @Autowired
    private KafkaTemplate<String, JobEvent> jobs;

    @Autowired
    private Received received;

    @Autowired
    private SubscriptionCache cache;

    @Autowired
    private MongoTemplate mongo;

    @BeforeEach
    void storeSubscriptions() {
        mongo.remove(new Query(), Subscription.class);
        mongo.insert(subscription(JAVA_FAN, List.of("java"), true));
        mongo.insert(subscription(GO_FAN, List.of("go"), true));
        mongo.insert(subscription(STOPPED, List.of("java"), false));
        mongo.insert(subscription(ANYTHING, List.of(), true));
        cache.refresh();
    }

    @Test
    void aNewJobIsPublishedForEachActiveUserItFits() {
        // Same key, so same partition: the old job is handled first, and would show up before the new one.
        send(job("Old Java Job").setFirstSeenAt(now).setPostedAt(now.minus(Duration.ofDays(60))));
        send(job("Java Developer", "Pune").setFirstSeenAt(now).setPostedAt(now));

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(received.matches)
                .extracting(JobMatched::getUserId)
                .containsExactlyInAnyOrder(JAVA_FAN, ANYTHING));
        assertThat(received.matches).allSatisfy(match -> {
            assertThat(match.getTitle()).isEqualTo("Java Developer");
            assertThat(match.getFingerprint()).isEqualTo("print-Java Developer");
            assertThat(match.getCompanyId()).isEqualTo("groww.in");
            assertThat(match.getLocations()).containsExactly("Pune");
            assertThat(match.getUrl()).isEqualTo("https://example.com/jobs/1");
            assertThat(match.getFirstSeenAt()).isEqualTo(now);
            assertThat(match.getPostedAt()).isEqualTo(now);
        });
    }

    private void send(JobEvent.Builder job) {
        jobs.send("jobs.new", "one-key", job.build()).join();
    }

    private static Subscription subscription(String userId, List<String> keywords, boolean active) {
        return new Subscription(userId, keywords, List.of(), List.of(), active);
    }

    /** Collects the matches. Its own group, so that it does not share events with anyone. */
    @TestConfiguration
    static class Received {

        final List<JobMatched> matches = new CopyOnWriteArrayList<>();

        @Bean
        NewTopics topics() {
            return new NewTopics(new NewTopic("jobs.new", 3, (short) 1), new NewTopic("matches", 3, (short) 1));
        }

        @KafkaListener(topics = "matches", groupId = "flow-test")
        void onMatch(JobMatched match) {
            matches.add(match);
        }
    }
}
