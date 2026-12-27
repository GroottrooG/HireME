package com.grootlabs.hireme.notifier.subscription;

import static org.assertj.core.api.Assertions.assertThat;

import com.grootlabs.hireme.testsupport.MongoTestContainer;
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

    private static final String USER = "user-1";

    @Autowired
    private SubscriptionStore store;

    @Autowired
    private MongoTemplate mongo;

    @BeforeEach
    void startWithoutSubscriptions() {
        mongo.remove(new Query(), Subscription.class);
    }

    @Test
    void startTurnsAlertsOnWithNoFilters() {
        Subscription subscription = store.start(USER);

        assertThat(subscription).isEqualTo(new Subscription(USER, List.of(), List.of(), List.of(), true));
        assertThat(mongo.findAll(Subscription.class)).containsExactly(subscription);
    }

    @Test
    void comingBackKeepsTheFilters() {
        store.start(USER);
        store.setFilter(USER, Filter.KEYWORDS, List.of("java"));
        store.stop(USER);

        Subscription subscription = store.start(USER);

        assertThat(subscription).isEqualTo(new Subscription(USER, List.of("java"), List.of(), List.of(), true));
    }

    @Test
    void stopTurnsAlertsOffAndKeepsTheFilters() {
        store.start(USER);
        store.setFilter(USER, Filter.LOCATIONS, List.of("pune"));

        assertThat(store.stop(USER)).contains(new Subscription(USER, List.of(), List.of("pune"), List.of(), false));
    }

    @Test
    void stoppingWithoutStartingCreatesNothing() {
        assertThat(store.stop(USER)).isEmpty();
        assertThat(mongo.findAll(Subscription.class)).isEmpty();
    }

    @Test
    void setFilterReplacesThatFilterOnly() {
        store.start(USER);
        store.setFilter(USER, Filter.KEYWORDS, List.of("java", "spring"));
        store.setFilter(USER, Filter.COMPANIES, List.of("groww.in"));

        assertThat(store.setFilter(USER, Filter.KEYWORDS, List.of("go")))
                .contains(new Subscription(USER, List.of("go"), List.of(), List.of("groww.in"), true));
    }

    @Test
    void anEmptyListRemovesTheFilter() {
        store.start(USER);
        store.setFilter(USER, Filter.KEYWORDS, List.of("java"));

        assertThat(store.setFilter(USER, Filter.KEYWORDS, List.of()))
                .contains(new Subscription(USER, List.of(), List.of(), List.of(), true));
    }

    @Test
    void settingAFilterWithoutStartingCreatesNothing() {
        assertThat(store.setFilter(USER, Filter.KEYWORDS, List.of("java"))).isEmpty();
        assertThat(mongo.findAll(Subscription.class)).isEmpty();
    }

    @Test
    void findsOnlyThatUser() {
        store.start(USER);
        store.start("user-2");
        store.setFilter("user-2", Filter.KEYWORDS, List.of("rust"));

        assertThat(store.find(USER)).contains(new Subscription(USER, List.of(), List.of(), List.of(), true));
        assertThat(store.find("nobody")).isEmpty();
    }
}
