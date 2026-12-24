package com.grootlabs.hireme.differ;

import static com.grootlabs.hireme.differ.Polls.MONDAY;
import static com.grootlabs.hireme.differ.Polls.TUESDAY;
import static com.grootlabs.hireme.differ.Polls.openJob;
import static com.grootlabs.hireme.differ.Polls.poll;
import static com.grootlabs.hireme.differ.Polls.withToken;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.grootlabs.hireme.schemas.BoardPolled;
import com.grootlabs.hireme.schemas.JobEvent;
import com.grootlabs.hireme.testsupport.KafkaTestContainer;
import com.grootlabs.hireme.testsupport.MongoTestContainer;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaAdmin.NewTopics;
import org.springframework.kafka.core.KafkaTemplate;
import org.testcontainers.kafka.ConfluentKafkaContainer;

/** The whole path: a poll goes in through a real Kafka, and the job events come out. */
@SpringBootTest
@Import({MongoTestContainer.class, KafkaTestContainer.class})
class DifferFlowTest {

    private static final Duration LIMIT = Duration.ofSeconds(20);

    @Autowired
    private KafkaTemplate<String, BoardPolled> polls;

    @Autowired
    private Received received;

    @Autowired
    private JobStore store;

    @Autowired
    private ConfluentKafkaContainer kafka;

    @Test
    void oneJobAddedAndOneRemovedGiveOneNewAndOneClosedEvent() {
        // The first poll: jobs that were already on the board, so no events.
        send(poll("flow", MONDAY, "1", "2"));
        // The same poll again, as after a crash. It must add nothing, and announce nothing.
        send(poll("flow", MONDAY, "1", "2"));
        send(poll("flow", TUESDAY, "2", "3"));

        Job removed = openJob("flow", "1", MONDAY).close();
        Job stayed = openJob("flow", "2", MONDAY);
        Job added = openJob("flow", "3", TUESDAY);
        await().atMost(LIMIT).untilAsserted(() -> {
            assertThat(store.findByBoard("flow")).containsExactlyInAnyOrder(removed, stayed, added);
            assertThat(externalIds(received.opened)).containsExactly("3");
            assertThat(externalIds(received.closed)).containsExactly("1");
        });
    }

    @Test
    void aLatePollFromACrawlerThatLostTheBoardClosesNothing() {
        send(withToken(2, poll("fenced", TUESDAY, "1", "2")));
        // Read from the board before job 2 was added, and published after the newer poll.
        send(withToken(1, poll("fenced", MONDAY, "1")));
        // Proves that the late poll was handled: this one is behind it on the same partition.
        send(withToken(3, poll("fenced", TUESDAY, "1", "2", "3")));

        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(store.findByBoard("fenced")).hasSize(3));
        assertThat(store.findByBoard("fenced")).extracting(Job::status).containsOnly(JobStatus.OPEN);
    }

    @Test
    void anEventThatCannotBeReadDoesNotStopTheNextOne() throws Exception {
        Map<String, Object> settings = Map.of("bootstrap.servers", kafka.getBootstrapServers());
        try (var producer = new KafkaProducer<>(settings, new StringSerializer(), new StringSerializer())) {
            // The same key puts both events on one partition, one behind the other.
            producer.send(new ProducerRecord<>("board.polled", "unreadable", "this is not Avro"))
                    .get();
        }
        send(poll("unreadable", MONDAY, "1"));

        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(store.findByBoard("unreadable")).hasSize(1));
    }

    private void send(BoardPolled poll) {
        polls.send("board.polled", poll.getBoardId(), poll).join();
    }

    private static List<String> externalIds(List<JobEvent> events) {
        return events.stream()
                .filter(event -> event.getCompanyId().equals("flow-company"))
                .map(JobEvent::getExternalId)
                .toList();
    }

    /** Collects the events that the differ sends. Its own group, so that it and the differ do not share events. */
    @TestConfiguration
    static class Received {

        final List<JobEvent> opened = new CopyOnWriteArrayList<>();
        final List<JobEvent> closed = new CopyOnWriteArrayList<>();

        @Bean
        NewTopics topics() {
            return new NewTopics(
                    new NewTopic("board.polled", 3, (short) 1),
                    new NewTopic("jobs.new", 3, (short) 1),
                    new NewTopic("jobs.closed", 3, (short) 1));
        }

        @KafkaListener(topics = "jobs.new", groupId = "flow-test")
        void onNew(JobEvent event) {
            opened.add(event);
        }

        @KafkaListener(topics = "jobs.closed", groupId = "flow-test")
        void onClosed(JobEvent event) {
            closed.add(event);
        }
    }
}
