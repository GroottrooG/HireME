package com.grootlabs.hireme.notifier.subscription;

import static org.assertj.core.api.Assertions.assertThat;

import com.grootlabs.hireme.testsupport.MongoTestContainer;
import java.time.Instant;
import java.util.List;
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
class SubscriptionStoreTest {

    private static final long CHAT = 555;
    private static final Instant MONDAY = Instant.parse("2026-12-14T10:00:00Z");
    private static final Instant TUESDAY = Instant.parse("2026-12-15T10:00:00Z");

    @Autowired
    private SubscriptionStore store;

    @Autowired
    private MongoTemplate mongo;

    @BeforeEach
    void startWithoutUsers() {
        mongo.remove(new Query(), User.class);
        mongo.remove(new Query(), Subscription.class);
    }

    @Test
    void startSignsTheUserUpWithAlertsOnAndNoFilters() {
        Subscription subscription = store.start(CHAT, MONDAY);

        assertThat(subscription).isEqualTo(new Subscription(CHAT, List.of(), List.of(), List.of(), true));
        assertThat(mongo.findAll(User.class)).containsExactly(new User(CHAT, MONDAY));
        assertThat(mongo.findAll(Subscription.class)).containsExactly(subscription);
    }

    @Test
    void comingBackKeepsTheFiltersAndTheSignUpTime() {
        store.start(CHAT, MONDAY);
        store.setFilter(CHAT, Filter.KEYWORDS, List.of("java"));
        store.stop(CHAT);

        Subscription subscription = store.start(CHAT, TUESDAY);

        assertThat(subscription).isEqualTo(new Subscription(CHAT, List.of("java"), List.of(), List.of(), true));
        assertThat(mongo.findAll(User.class)).containsExactly(new User(CHAT, MONDAY));
    }

    @Test
    void stopTurnsAlertsOffAndKeepsTheFilters() {
        store.start(CHAT, MONDAY);
        store.setFilter(CHAT, Filter.LOCATIONS, List.of("pune"));

        assertThat(store.stop(CHAT)).contains(new Subscription(CHAT, List.of(), List.of("pune"), List.of(), false));
    }

    @Test
    void stoppingWithoutStartingCreatesNothing() {
        assertThat(store.stop(CHAT)).isEmpty();
        assertThat(mongo.findAll(Subscription.class)).isEmpty();
    }

    @Test
    void setFilterReplacesThatFilterOnly() {
        store.start(CHAT, MONDAY);
        store.setFilter(CHAT, Filter.KEYWORDS, List.of("java", "spring"));
        store.setFilter(CHAT, Filter.COMPANIES, List.of("groww.in"));

        assertThat(store.setFilter(CHAT, Filter.KEYWORDS, List.of("go")))
                .contains(new Subscription(CHAT, List.of("go"), List.of(), List.of("groww.in"), true));
    }

    @Test
    void anEmptyListRemovesTheFilter() {
        store.start(CHAT, MONDAY);
        store.setFilter(CHAT, Filter.KEYWORDS, List.of("java"));

        assertThat(store.setFilter(CHAT, Filter.KEYWORDS, List.of()))
                .contains(new Subscription(CHAT, List.of(), List.of(), List.of(), true));
    }

    @Test
    void settingAFilterWithoutStartingCreatesNothing() {
        assertThat(store.setFilter(CHAT, Filter.KEYWORDS, List.of("java"))).isEmpty();
        assertThat(mongo.findAll(Subscription.class)).isEmpty();
    }

    @Test
    void findsOnlyThatUser() {
        store.start(CHAT, MONDAY);
        store.start(777, MONDAY);
        store.setFilter(777, Filter.KEYWORDS, List.of("rust"));

        assertThat(store.find(CHAT)).contains(new Subscription(CHAT, List.of(), List.of(), List.of(), true));
        assertThat(store.find(999)).isEmpty();
    }
}
