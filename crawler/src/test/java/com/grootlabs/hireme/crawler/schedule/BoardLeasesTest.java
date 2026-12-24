package com.grootlabs.hireme.crawler.schedule;

import static org.assertj.core.api.Assertions.assertThat;

import com.grootlabs.hireme.crawler.company.AtsType;
import com.grootlabs.hireme.testsupport.MongoTestContainer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

/** Two crawlers, A and B, on one real MongoDB. No sleeping: "later" is only a later {@code now}. */
@SpringBootTest
@Import(MongoTestContainer.class)
class BoardLeasesTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");
    private static final Duration LEASE = Duration.ofSeconds(60);
    private static final int INTERVAL_SEC = 600;
    private static final List<AtsType> LEVER = List.of(AtsType.LEVER);

    @Autowired
    private MongoTemplate mongo;

    private BoardLeases a;
    private BoardLeases b;

    @BeforeEach
    void startWithoutBoards() {
        mongo.remove(new Query(), ScheduledBoard.class);
        a = new BoardLeases(mongo, new LeaseProperties("a", LEASE));
        b = new BoardLeases(mongo, new LeaseProperties("b", LEASE));
    }

    @Test
    void aClaimedBoardHasItsOwnerItsEndAndTokenOne() {
        save("acme", AtsType.LEVER, NOW);

        ScheduledBoard claimed = a.claimNext(LEVER, NOW).orElseThrow();

        assertThat(claimed.leaseOwner()).isEqualTo("a");
        assertThat(claimed.leaseUntil()).isEqualTo(NOW.plus(LEASE));
        assertThat(claimed.fencingToken()).isEqualTo(1);
        assertThat(board("acme")).isEqualTo(claimed);
    }

    @Test
    void aBoardThatIsClaimedCannotBeClaimedAgainUntilItsLeaseEnds() {
        save("acme", AtsType.LEVER, NOW);
        a.claimNext(LEVER, NOW);

        assertThat(b.claimNext(LEVER, NOW)).isEmpty();
        assertThat(b.claimNext(LEVER, NOW.plus(LEASE))).isEmpty();
    }

    @Test
    void theLongestWaitingBoardComesFirst() {
        save("newest", AtsType.LEVER, NOW);
        save("oldest", AtsType.LEVER, NOW.minusSeconds(20));
        save("middle", AtsType.LEVER, NOW.minusSeconds(10));

        assertThat(a.claimNext(LEVER, NOW)).map(ScheduledBoard::id).contains("oldest");
        assertThat(a.claimNext(LEVER, NOW)).map(ScheduledBoard::id).contains("middle");
        assertThat(a.claimNext(LEVER, NOW)).map(ScheduledBoard::id).contains("newest");
    }

    @Test
    void boardsThatAreNotDueOrHaveNoAdapterAreLeftAlone() {
        save("later", AtsType.LEVER, NOW.plusSeconds(1));
        save("unsupported", AtsType.WORKDAY, NOW);

        assertThat(a.claimNext(LEVER, NOW)).isEmpty();
        assertThat(a.claimNext(List.of(), NOW)).isEmpty();
        assertThat(mongo.findAll(ScheduledBoard.class))
                .extracting(ScheduledBoard::fencingToken)
                .containsOnlyNulls();
    }

    @Test
    void anExpiredLeaseCanBeTakenOverWithAHigherToken() {
        save("acme", AtsType.LEVER, NOW);
        a.claimNext(LEVER, NOW); // and then a dies
        Instant afterTheLease = NOW.plus(LEASE).plusMillis(1);

        ScheduledBoard takenOver = b.claimNext(LEVER, afterTheLease).orElseThrow();

        assertThat(takenOver.leaseOwner()).isEqualTo("b");
        assertThat(takenOver.leaseUntil()).isEqualTo(afterTheLease.plus(LEASE));
        assertThat(takenOver.fencingToken()).isEqualTo(2);
    }

    @Test
    void releaseFreesTheBoardAndSchedulesTheNextPoll() {
        save("acme", AtsType.LEVER, NOW);
        ScheduledBoard claimed = a.claimNext(LEVER, NOW).orElseThrow();
        Instant finished = NOW.plusSeconds(5);
        Instant nextPoll = finished.plusSeconds(INTERVAL_SEC);

        assertThat(a.release(claimed, BoardHealth.FAILING, finished)).isTrue();

        // The token stays: it must never go down.
        assertThat(board("acme"))
                .isEqualTo(new ScheduledBoard(
                        "acme",
                        "acme",
                        AtsType.LEVER,
                        "acme",
                        null,
                        INTERVAL_SEC,
                        nextPoll,
                        finished,
                        BoardHealth.FAILING,
                        null,
                        null,
                        1L));
        assertThat(b.claimNext(LEVER, nextPoll.minusMillis(1))).isEmpty();
        assertThat(b.claimNext(LEVER, nextPoll))
                .map(ScheduledBoard::fencingToken)
                .contains(2L);
    }

    @Test
    void aCrawlerThatLostTheBoardCannotReleaseIt() {
        save("acme", AtsType.LEVER, NOW);
        ScheduledBoard lost = a.claimNext(LEVER, NOW).orElseThrow();
        Instant afterTheLease = NOW.plus(LEASE).plusMillis(1);
        ScheduledBoard takenOver = b.claimNext(LEVER, afterTheLease).orElseThrow();

        assertThat(a.release(lost, BoardHealth.OK, afterTheLease)).isFalse();

        assertThat(board("acme")).isEqualTo(takenOver);
    }

    @Test
    void aCrawlerThatClaimedTheSameBoardAgainCannotReleaseItWithTheOldToken() {
        // Both claims have the same owner, so only the token can tell them apart.
        save("acme", AtsType.LEVER, NOW);
        ScheduledBoard first = a.claimNext(LEVER, NOW).orElseThrow();
        Instant afterTheLease = NOW.plus(LEASE).plusMillis(1);
        ScheduledBoard second = a.claimNext(LEVER, afterTheLease).orElseThrow();

        assertThat(a.release(first, BoardHealth.OK, afterTheLease)).isFalse();

        assertThat(board("acme")).isEqualTo(second);
    }

    @Test
    void threeCrawlersAtOnceClaimEachOf50BoardsOnce() throws Exception {
        for (int i = 0; i < 50; i++) {
            save("board-" + i, AtsType.LEVER, NOW);
        }
        var c = new BoardLeases(mongo, new LeaseProperties("c", LEASE));
        var claimed = new ConcurrentLinkedQueue<String>();
        var start = new CountDownLatch(1); // so that all three begin together

        try (var threads = Executors.newFixedThreadPool(3)) {
            List<Future<?>> crawlers = new ArrayList<>();
            for (BoardLeases crawler : List.of(a, b, c)) {
                crawlers.add(threads.submit(() -> {
                    start.await();
                    Optional<ScheduledBoard> next;
                    while ((next = crawler.claimNext(LEVER, NOW)).isPresent()) {
                        claimed.add(next.get().id());
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> crawler : crawlers) {
                crawler.get(30, TimeUnit.SECONDS); // also reports an exception from the thread
            }
        }

        assertThat(claimed).hasSize(50).doesNotHaveDuplicates();
    }

    private void save(String id, AtsType adapter, Instant nextPollAt) {
        mongo.insert(new ScheduledBoard(
                id, id, adapter, id, null, INTERVAL_SEC, nextPollAt, null, BoardHealth.OK, null, null, null));
    }

    private ScheduledBoard board(String id) {
        return mongo.findById(id, ScheduledBoard.class);
    }
}
