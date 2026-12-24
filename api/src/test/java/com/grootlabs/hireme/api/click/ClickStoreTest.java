package com.grootlabs.hireme.api.click;

import static org.assertj.core.api.Assertions.assertThat;

import com.grootlabs.hireme.testsupport.MongoTestContainer;
import java.time.Instant;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

/** Uses a real MongoDB in Docker. */
@SpringBootTest
@Import(MongoTestContainer.class)
class ClickStoreTest {

    private static final String JOB = "https://example.com/jobs/1";
    private static final Instant MONDAY = Instant.parse("2026-12-21T10:00:00Z");
    private static final Instant TUESDAY = Instant.parse("2026-12-22T10:00:00Z");

    @Autowired
    private ClickStore store;

    @Autowired
    private MongoTemplate mongo;

    @BeforeEach
    void storeOneLinkAsTheNotifierWritesIt() {
        mongo.remove(new Query(), ApplyLink.class);
        // A raw document without click fields, because the notifier does not write them.
        mongo.insert(
                new Document("_id", "abc")
                        .append("chatId", 555L)
                        .append("jobId", "print-1")
                        .append("url", JOB)
                        .append("createdAt", MONDAY),
                "apply_links");
    }

    @Test
    void aClickReturnsTheJobsAddressAndIsCounted() {
        assertThat(store.click("abc", MONDAY)).contains(JOB);

        assertThat(mongo.findAll(ApplyLink.class)).containsExactly(new ApplyLink("abc", JOB, 1, MONDAY));
    }

    @Test
    void aSecondClickAddsOneAndKeepsTheFirstTime() {
        store.click("abc", MONDAY);

        assertThat(store.click("abc", TUESDAY)).contains(JOB);

        assertThat(mongo.findAll(ApplyLink.class)).containsExactly(new ApplyLink("abc", JOB, 2, MONDAY));
    }

    @Test
    void aClickKeepsWhatTheNotifierWrote() {
        store.click("abc", MONDAY);

        assertThat(mongo.findById("abc", Document.class, "apply_links"))
                .containsEntry("chatId", 555L)
                .containsEntry("jobId", "print-1");
    }

    @Test
    void anUnknownIdIsEmptyAndCreatesNothing() {
        assertThat(store.click("made-up", MONDAY)).isEmpty();

        assertThat(mongo.findAll(ApplyLink.class)).extracting(ApplyLink::id).containsExactly("abc");
    }
}
