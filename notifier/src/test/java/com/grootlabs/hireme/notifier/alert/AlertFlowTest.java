package com.grootlabs.hireme.notifier.alert;

import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.grootlabs.hireme.notifier.alert.Matches.CHAT;
import static com.grootlabs.hireme.notifier.alert.Matches.NOW;
import static com.grootlabs.hireme.notifier.alert.Matches.USER;
import static com.grootlabs.hireme.notifier.alert.Matches.match;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.grootlabs.hireme.notifier.user.Channel;
import com.grootlabs.hireme.notifier.user.User;
import com.grootlabs.hireme.schemas.JobMatched;
import com.grootlabs.hireme.testsupport.KafkaTestContainer;
import com.grootlabs.hireme.testsupport.MongoTestContainer;
import io.confluent.kafka.serializers.KafkaAvroSerializer;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.kafka.ConfluentKafkaContainer;

/** The whole path: a match goes in through a real Kafka, and the alert reaches Telegram, which WireMock plays. */
@SpringBootTest(properties = "spring.kafka.listener.auto-startup=true")
@Import({MongoTestContainer.class, KafkaTestContainer.class})
class AlertFlowTest {

    private static final String SEND_MESSAGE = "/bot123456:test-token/sendMessage";

    @RegisterExtension
    static final WireMockExtension TELEGRAM = WireMockExtension.newInstance().build();

    @DynamicPropertySource
    static void useTheFakeTelegram(DynamicPropertyRegistry registry) {
        registry.add("notifier.telegram.base-url", TELEGRAM::baseUrl);
    }

    @Autowired
    private ConfluentKafkaContainer kafka;

    @Autowired
    private MongoTemplate mongo;

    @Autowired
    private FakeSender fake;

    @BeforeEach
    void startEmpty() {
        mongo.remove(new Query(), User.class);
        mongo.remove(new Query(), Alert.class);
        TELEGRAM.resetAll();
    }

    @Test
    void aMatchReachesTheUserOnceAndIsStoredWithItsLatency() throws Exception {
        TELEGRAM.stubFor(post(SEND_MESSAGE).willReturn(okJson("""
                        {"ok": true, "result": {"message_id": 5, "date": 1766300000, "chat": {"id": 555, "type": "private"}}}
                        """)));
        mongo.insert(new User(USER, NOW, List.of(Channel.telegram(CHAT))));
        Instant aMinuteAgo = Instant.now().minusSeconds(60);
        JobMatched first = match().setFirstSeenAt(aMinuteAgo).build();
        JobMatched second =
                match().setFingerprint("print-2").setFirstSeenAt(aMinuteAgo).build();

        // The first one twice, as after a crash. All have one key, so they are handled in this order.
        send(first, first, second);

        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(mongo.findAll(Alert.class)).hasSize(2));
        assertThat(mongo.findAll(Alert.class)).extracting(Alert::jobId).containsExactlyInAnyOrder("print-1", "print-2");
        assertThat(mongo.findAll(Alert.class))
                .allSatisfy(alert -> assertThat(alert.latencyMs()).isBetween(60_000L, 120_000L));
        TELEGRAM.verify(
                2,
                postRequestedFor(urlEqualTo(SEND_MESSAGE))
                        .withRequestBody(matchingJsonPath("$[?(@.chat_id == " + CHAT + ")]")));
    }

    @Test
    void aUserWithoutTelegramIsReachedByANewSenderAlone() throws Exception {
        // FakeSender below is all that a new channel needs: no other class knows about it.
        mongo.insert(new User(USER, NOW, List.of(new Channel("fake", "asha", true, true))));

        send(match().build());

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(mongo.findAll(Alert.class))
                .extracting(Alert::id)
                .containsExactly("user-1:print-1:fake"));
        assertThat(fake.addresses).containsExactly("asha");
        TELEGRAM.verify(0, postRequestedFor(urlEqualTo(SEND_MESSAGE)));
    }

    private void send(JobMatched... matches) throws Exception {
        Map<String, Object> settings =
                Map.of("bootstrap.servers", kafka.getBootstrapServers(), "schema.registry.url", "mock://notifier");
        var values = new KafkaAvroSerializer();
        values.configure(settings, false);
        try (var producer = new KafkaProducer<String, Object>(settings, new StringSerializer(), values)) {
            for (JobMatched match : List.of(matches)) {
                producer.send(new ProducerRecord<>("matches", "one-key", match)).get();
            }
        }
    }

    /** A channel that exists only in this test. */
    @TestConfiguration
    static class FakeSender implements ChannelSender {

        final List<String> addresses = new CopyOnWriteArrayList<>();

        @Override
        public String type() {
            return "fake";
        }

        @Override
        public void send(String address, JobAlert alert) {
            addresses.add(address);
        }
    }
}
