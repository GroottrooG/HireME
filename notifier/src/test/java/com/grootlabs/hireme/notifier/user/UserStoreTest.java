package com.grootlabs.hireme.notifier.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.grootlabs.hireme.testsupport.MongoTestContainer;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

/** Uses a real MongoDB in Docker. */
@SpringBootTest
@Import(MongoTestContainer.class)
class UserStoreTest {

    private static final Instant MONDAY = Instant.parse("2026-12-14T10:00:00Z");
    private static final Instant TUESDAY = Instant.parse("2026-12-15T10:00:00Z");
    private static final Channel TELEGRAM = Channel.telegram(555);
    private static final Channel EMAIL = new Channel("email", "asha@example.com", false, true);

    @Autowired
    private UserStore store;

    @Autowired
    private MongoTemplate mongo;

    @BeforeEach
    void startWithoutUsers() {
        // Removes the documents and not the collection: dropping it would drop the index too.
        mongo.remove(new Query(), User.class);
    }

    @Test
    void signingUpStoresAUserWithTheirChannel() {
        User user = store.signUp(TELEGRAM, MONDAY);

        assertThat(user).isEqualTo(new User(user.id(), MONDAY, List.of(TELEGRAM)));
        assertThat(mongo.findAll(User.class)).containsExactly(user);
    }

    @Test
    void theIdIsNotMadeFromTheAddress() {
        String first = store.signUp(TELEGRAM, MONDAY).id();
        mongo.remove(new Query(), User.class);

        assertThat(store.signUp(TELEGRAM, MONDAY).id()).isNotBlank().isNotEqualTo(first);
    }

    @Test
    void signingUpAgainGivesTheSameUserAndKeepsTheSignUpTime() {
        User user = store.signUp(TELEGRAM, MONDAY);

        assertThat(store.signUp(TELEGRAM, TUESDAY)).isEqualTo(user);
        assertThat(mongo.findAll(User.class)).containsExactly(user);
    }

    @Test
    void aUserWithoutTelegramCanSignUp() {
        User user = store.signUp(EMAIL, MONDAY);

        assertThat(user.channels()).containsExactly(EMAIL);
        assertThat(store.find(user.id())).contains(user);
    }

    @Test
    void findsAUserByIdAndByChannel() {
        User onTelegram = store.signUp(TELEGRAM, MONDAY);
        User onEmail = store.signUp(EMAIL, MONDAY);

        assertThat(store.find(onTelegram.id())).contains(onTelegram);
        assertThat(store.findByChannel("telegram", "555")).contains(onTelegram);
        assertThat(store.findByChannel("email", "asha@example.com")).contains(onEmail);
        assertThat(store.find("nobody")).isEmpty();
        assertThat(store.findByChannel("telegram", "777")).isEmpty();
    }

    @Test
    void theTypeAndTheAddressMustBeOfTheSameChannel() {
        // Has a telegram channel, and has the address 777, but not telegram 777.
        mongo.insert(new User("user-1", MONDAY, List.of(TELEGRAM, new Channel("sms", "777", true, true))));

        assertThat(store.findByChannel("telegram", "777")).isEmpty();
        assertThat(store.findByChannel("sms", "777")).isPresent();
    }

    @Test
    void findingAUserByChannelUsesTheIndex() {
        var find = new Document("find", "users")
                .append("filter", UserStore.channelQuery("telegram", "555").getQueryObject());

        Document plan = mongo.executeCommand(new Document("explain", find).append("verbosity", "queryPlanner"));

        assertThat(plan.get("queryPlanner", Document.class)
                        .get("winningPlan", Document.class)
                        .toJson())
                .contains("IXSCAN")
                .doesNotContain("COLLSCAN");
    }

    @Test
    void twoUsersCannotHaveTheSameChannel() {
        mongo.insert(new User("user-1", MONDAY, List.of(TELEGRAM)));

        assertThatThrownBy(() -> mongo.insert(new User("user-2", MONDAY, List.of(EMAIL, TELEGRAM))))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void theIndexIgnoresUsersWithoutChannels() {
        // Users from before the migration have no channels. Two of them must not count as duplicates.
        mongo.getCollection("users").insertMany(List.of(new Document("_id", 1L), new Document("_id", 2L)));

        assertThat(mongo.getCollection("users").countDocuments()).isEqualTo(2);
    }

    @Test
    void signingUpManyTimesAtOnceMakesOneUser() throws Exception {
        // One round can miss the race by luck, so many rounds, each with a new address.
        for (long chat = 1; chat <= 100; chat++) {
            assertThat(signUpAtOnce(Channel.telegram(chat))).hasSize(1);
        }
        assertThat(mongo.findAll(User.class)).hasSize(100);
    }

    /** Eight callers sign up with one channel at the same moment. Returns the different user ids they got. */
    private Set<String> signUpAtOnce(Channel channel) throws Exception {
        int callers = 8;
        var together = new CyclicBarrier(callers);
        Set<String> ids = ConcurrentHashMap.newKeySet();
        Callable<Boolean> signUp = () -> {
            together.await();
            return ids.add(store.signUp(channel, MONDAY).id());
        };

        try (var threads = Executors.newFixedThreadPool(callers)) {
            List<Callable<Boolean>> calls =
                    Stream.generate(() -> signUp).limit(callers).toList();
            for (Future<Boolean> call : threads.invokeAll(calls)) {
                call.get(); // throws if that caller failed
            }
        }

        return ids;
    }
}
