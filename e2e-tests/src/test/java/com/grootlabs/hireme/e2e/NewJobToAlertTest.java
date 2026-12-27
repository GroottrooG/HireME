package com.grootlabs.hireme.e2e;

import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import com.grootlabs.hireme.crawler.CrawlerApplication;
import com.grootlabs.hireme.differ.DifferApplication;
import com.grootlabs.hireme.matcher.MatcherApplication;
import com.grootlabs.hireme.notifier.NotifierApplication;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.testcontainers.kafka.ConfluentKafkaContainer;
import org.testcontainers.mongodb.MongoDBContainer;

/**
 * The four real services, one real Kafka and one real MongoDB. WireMock plays the job board and Telegram.
 *
 * <p>All services run in this JVM, so the in-memory schema registry (mock://) is shared between them.
 */
class NewJobToAlertTest {

    private static final String USER = "user-1";
    private static final String SEND_MESSAGE = "/bot123456:test-token/sendMessage";

    private static final ConfluentKafkaContainer KAFKA =
            new ConfluentKafkaContainer("confluentinc/cp-kafka:7.8.0").withEnv("KAFKA_HEAP_OPTS", "-Xms256m -Xmx512m");
    private static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7.0");

    @RegisterExtension
    static final WireMockExtension INTERNET = WireMockExtension.newInstance().build();

    private static final List<ConfigurableApplicationContext> SERVICES = new ArrayList<>();

    @BeforeAll
    static void startServers() throws Exception {
        Stream.of(KAFKA, MONGO).parallel().forEach(container -> container.start());
        try (Admin admin = Admin.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
            admin.createTopics(Stream.of("board.polled", "jobs.new", "jobs.closed", "matches")
                            .map(name -> new NewTopic(name, 3, (short) 1))
                            .toList())
                    .all()
                    .get();
        }
    }

    @AfterAll
    static void stopServers() {
        SERVICES.reversed().forEach(ConfigurableApplicationContext::close);
        KAFKA.stop();
        MONGO.stop();
    }

    @Test
    void aJobAddedAfterTheFirstPollReachesTheUsersItFitsOnTelegram() {
        Instant now = Instant.now();
        // Already on the board at its first poll. It fits the user and is two days old, so before KAN-57 it was
        // announced, although it was not new.
        String onTheBoard = """
                {"id": 4, "title": "Java Lead", "absolute_url": "https://example.com/jobs/4",
                 "location": {"name": "Bangalore"}, "first_published": "%s"}
                """.formatted(now.minus(Duration.ofDays(2)));
        INTERNET.stubFor(get(urlPathEqualTo("/greenhouse/groww/jobs"))
                .inScenario("board")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(okJson("""
                        {"jobs": [%s]}
                        """.formatted(onTheBoard)))
                .willSetStateTo("jobs added"));
        INTERNET.stubFor(get(urlPathEqualTo("/greenhouse/groww/jobs"))
                .inScenario("board")
                .whenScenarioStateIs("jobs added")
                .willReturn(okJson("""
                        {"jobs": [
                          %1$s,
                          {"id": 1, "title": "Java Developer", "absolute_url": "https://example.com/jobs/1",
                           "location": {"name": "Bangalore"}, "first_published": "%2$s"},
                          {"id": 2, "title": "JavaScript Developer", "absolute_url": "https://example.com/jobs/2",
                           "location": {"name": "Bangalore"}, "first_published": "%2$s"},
                          {"id": 3, "title": "Java Architect", "absolute_url": "https://example.com/jobs/3",
                           "location": {"name": "Bangalore"}, "first_published": "%3$s"}
                        ]}
                        """.formatted(onTheBoard, now, now.minus(Duration.ofDays(60))))));
        INTERNET.stubFor(post(SEND_MESSAGE).willReturn(okJson("""
                        {"ok": true, "result": {"message_id": 5, "chat": {"id": 555}}}
                        """)));

        MongoTemplate mongo = start(NotifierApplication.class, "notifier").getBean(MongoTemplate.class);
        // What /start, /keywords java and /locations bangalore store.
        mongo.insert(
                new Document("_id", USER)
                        .append("createdAt", Date.from(now))
                        .append(
                                "channels",
                                List.of(new Document("type", "telegram")
                                        .append("address", "555")
                                        .append("verified", true)
                                        .append("enabled", true))),
                "users");
        mongo.insert(
                new Document("_id", USER)
                        .append("keywords", List.of("java"))
                        .append("locations", List.of("bangalore"))
                        .append("companies", List.of())
                        .append("active", true),
                "subscriptions");
        // The crawler makes this board itself, but only after its first poll. It looks for due boards every 30 s,
        // and with a 1 s interval this board is due each time: the first poll at once, the second 30 s later.
        mongo.insert(
                new Document("_id", "groww.in")
                        .append("companyId", "groww.in")
                        .append("adapter", "GREENHOUSE")
                        .append("slug", "groww")
                        .append("pollIntervalSec", 1)
                        .append("nextPollAt", Date.from(now))
                        .append("health", "OK"),
                "boards");
        start(MatcherApplication.class, "matcher");
        start(DifferApplication.class, "differ");
        start(CrawlerApplication.class, "crawler");

        await().atMost(Duration.ofSeconds(90))
                .untilAsserted(() -> assertThat(alerts(mongo)).isNotEmpty());
        // All three jobs were announced together. Wait until no more alerts come, not only until the first.
        await().during(Duration.ofSeconds(3))
                .atMost(Duration.ofSeconds(10))
                .until(() -> alerts(mongo).size() == 1);

        // Not the Java Lead from the first poll, not the JavaScript job, and not the one from two months ago.
        INTERNET.verify(1, postRequestedFor(urlEqualTo(SEND_MESSAGE)));
        INTERNET.verify(postRequestedFor(urlEqualTo(SEND_MESSAGE))
                .withRequestBody(matchingJsonPath("$.text", containing("Java Developer")))
                .withRequestBody(equalToJson("""
                        {
                          "chat_id": 555,
                          "parse_mode": "HTML",
                          "reply_markup": {"inline_keyboard": [[{"text": "Apply", "url": "https://example.com/jobs/1"}]]}
                        }
                        """, true, true)));
        assertThat(alerts(mongo).getFirst().getLong("latencyMs")).isBetween(0L, 60_000L);
    }

    private static List<Document> alerts(MongoTemplate mongo) {
        return mongo.findAll(Document.class, "alerts");
    }

    private static ConfigurableApplicationContext start(Class<?> application, String module) {
        // Every service has an application.yaml, and on one classpath only the first would be found. So each is
        // pointed at its own file.
        ConfigurableApplicationContext service = new SpringApplicationBuilder(application)
                .run(
                        "--spring.config.location=file:../" + module + "/src/main/resources/application.yaml",
                        "--MONGODB_URI=" + MONGO.getReplicaSetUrl("hireme"),
                        "--KAFKA_BOOTSTRAP_SERVERS=" + KAFKA.getBootstrapServers(),
                        "--SCHEMA_REGISTRY_URL=mock://e2e",
                        "--spring.kafka.producer.properties.auto.register.schemas=true",
                        // A service may publish before the next one listens.
                        "--spring.kafka.consumer.auto-offset-reset=earliest",
                        "--crawler.greenhouse.url=" + INTERNET.baseUrl() + "/greenhouse",
                        "--crawler.lever.url=" + INTERNET.baseUrl() + "/lever",
                        "--notifier.telegram.base-url=" + INTERNET.baseUrl(),
                        "--notifier.telegram.bot-token=123456:test-token",
                        "--notifier.polling.enabled=false");
        SERVICES.add(service);
        return service;
    }
}
