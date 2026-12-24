package com.grootlabs.hireme.crawler.schedule;

import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.grootlabs.hireme.crawler.company.AtsType;
import com.grootlabs.hireme.schemas.BoardPolled;
import com.grootlabs.hireme.testsupport.KafkaTestContainer;
import com.grootlabs.hireme.testsupport.MongoTestContainer;
import io.confluent.kafka.serializers.KafkaAvroDeserializer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.kafka.ConfluentKafkaContainer;

/** The whole path: a fake job board, then the real poller, MongoDB and Kafka. */
@SpringBootTest
@Import({MongoTestContainer.class, KafkaTestContainer.class})
class BoardPolledFlowTest {

    private static final int PARTITIONS = 3;

    @RegisterExtension
    static final WireMockExtension JOB_BOARD = WireMockExtension.newInstance().build();

    @DynamicPropertySource
    static void useTheFakeJobBoard(DynamicPropertyRegistry properties) {
        properties.add("crawler.lever.url", JOB_BOARD::baseUrl);
    }

    @Autowired
    private BoardPoller poller;

    @Autowired
    private MongoTemplate mongo;

    @Autowired
    private KafkaAdmin admin;

    @Autowired
    private ConfluentKafkaContainer kafka;

    @BeforeEach
    void startWithoutBoards() {
        mongo.remove(new Query(), ScheduledBoard.class);
        admin.createOrModifyTopics(new NewTopic("board.polled", PARTITIONS, (short) 1));
    }

    @Test
    void aPollBecomesOneEvent() {
        jobBoardReturns("one-event", job("1", "Java Developer", ""));
        saveDueBoard("one-event");

        poller.pollDueBoards();

        assertThat(eventsOf("one-event", 1)).singleElement().satisfies(message -> {
            assertThat(message.value().getBoardId()).isEqualTo("one-event");
            assertThat(message.value().getAdapter()).isEqualTo("lever");
            assertThat(message.value().getFencingToken()).isEqualTo(1);
            assertThat(message.value().getJobs()).singleElement().satisfies(job -> assertThat(job.getTitle())
                    .isEqualTo("Java Developer"));
        });
        assertThat(mongo.findById("one-event", ScheduledBoard.class).health()).isEqualTo(BoardHealth.OK);
    }

    @Test
    void allEventsOfABoardLandOnOnePartitionInOrder() {
        jobBoardReturns("same-partition", job("1", "Java Developer", ""));
        for (int i = 0; i < 4; i++) {
            saveDueBoard("same-partition");
            poller.pollDueBoards();
        }

        var messages = eventsOf("same-partition", 4);

        assertThat(messages).hasSize(4);
        assertThat(messages)
                .extracting(ConsumerRecord::partition)
                .containsOnly(messages.getFirst().partition());
        assertThat(messages)
                .extracting(message -> message.value().getPolledAt())
                .isSorted();
    }

    @Test
    void publishesABoardThatIsBiggerThanKafkasDefaultLimit() {
        String description = "We are looking for an experienced Java developer. ".repeat(200);
        String jobs = IntStream.range(0, 300)
                .mapToObj(id -> job(String.valueOf(id), "Java Developer " + id, description))
                .collect(Collectors.joining(","));
        jobBoardReturns("big-board", jobs);
        saveDueBoard("big-board");

        poller.pollDueBoards();

        assertThat(eventsOf("big-board", 1))
                .singleElement()
                .satisfies(message -> assertThat(message.value().getJobs()).hasSize(300));
    }

    private static void jobBoardReturns(String slug, String jobs) {
        JOB_BOARD.stubFor(WireMock.get(urlPathEqualTo("/" + slug)).willReturn(okJson("[" + jobs + "]")));
    }

    private static String job(String id, String title, String description) {
        return """
                {"id": "%s", "text": "%s", "hostedUrl": "https://acme.example/%s", "descriptionPlain": "%s"}""".formatted(id, title, id, description);
    }

    private void saveDueBoard(String slug) {
        Instant due = Instant.now().minusSeconds(1);
        mongo.save(new ScheduledBoard(
                slug, slug, AtsType.LEVER, slug, null, 600, due, null, BoardHealth.OK, null, null, null));
    }

    /** Reads the topic from the start until it has found the expected number of events, or 15 seconds have passed. */
    private List<ConsumerRecord<String, BoardPolled>> eventsOf(String boardId, int expected) {
        Map<String, Object> settings = Map.of(
                "bootstrap.servers",
                kafka.getBootstrapServers(),
                "key.deserializer",
                StringDeserializer.class,
                "value.deserializer",
                KafkaAvroDeserializer.class,
                "schema.registry.url",
                "mock://crawler",
                "specific.avro.reader",
                true);
        List<ConsumerRecord<String, BoardPolled>> found = new ArrayList<>();
        try (var consumer = new KafkaConsumer<String, BoardPolled>(settings)) {
            var partitions = IntStream.range(0, PARTITIONS)
                    .mapToObj(partition -> new TopicPartition("board.polled", partition))
                    .toList();
            consumer.assign(partitions);
            consumer.seekToBeginning(partitions);
            Instant deadline = Instant.now().plusSeconds(15);
            while (found.size() < expected && Instant.now().isBefore(deadline)) {
                consumer.poll(Duration.ofMillis(500)).forEach(message -> {
                    if (message.key().equals(boardId)) {
                        found.add(message);
                    }
                });
            }
        }
        return found;
    }
}
