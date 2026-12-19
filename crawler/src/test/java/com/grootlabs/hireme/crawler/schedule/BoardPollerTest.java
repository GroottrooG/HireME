package com.grootlabs.hireme.crawler.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.grootlabs.hireme.crawler.ats.AtsAdapter;
import com.grootlabs.hireme.crawler.ats.Board;
import com.grootlabs.hireme.crawler.ats.FetchResult;
import com.grootlabs.hireme.crawler.company.AtsType;
import com.grootlabs.hireme.testsupport.MongoTestContainer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

@SpringBootTest
@Import(MongoTestContainer.class)
class BoardPollerTest {

    private final FakeAdapter adapter = new FakeAdapter();
    private final BoardPolledPublisher publisher = mock(BoardPolledPublisher.class);

    @Autowired
    private MongoTemplate mongo;

    private BoardPoller poller;

    @BeforeEach
    void startWithoutBoards() {
        mongo.remove(new Query(), ScheduledBoard.class);
        poller = new BoardPoller(mongo, Map.of(AtsType.LEVER, adapter), publisher);
    }

    @Test
    void pollsADueBoardAndSchedulesTheNextPoll() {
        save("ok", AtsType.LEVER, Instant.now().minusSeconds(1));

        poller.pollDueBoards();

        assertThat(adapter.polled).containsExactly("ok");
        assertPolled("ok", BoardHealth.OK);
    }

    @Test
    void skipsABoardThatIsNotDue() {
        save("ok", AtsType.LEVER, Instant.now().plusSeconds(60));

        poller.pollDueBoards();

        assertThat(adapter.polled).isEmpty();
    }

    @Test
    void skipsABoardWithoutAnAdapter() {
        save("ok", AtsType.WORKDAY, Instant.now().minusSeconds(1));

        poller.pollDueBoards();

        assertThat(adapter.polled).isEmpty();
        assertThat(board("ok").lastPolledAt()).isNull();
    }

    @Test
    void aFailedPollAlsoWaitsForTheNextInterval() {
        save("failed", AtsType.LEVER, Instant.now().minusSeconds(1));

        poller.pollDueBoards();

        assertPolled("failed", BoardHealth.FAILING);
    }

    @Test
    void oneBrokenBoardDoesNotStopTheOthers() {
        save("ok-1", AtsType.LEVER, Instant.now().minusSeconds(3));
        save("throws", AtsType.LEVER, Instant.now().minusSeconds(2));
        save("ok-2", AtsType.LEVER, Instant.now().minusSeconds(1));

        poller.pollDueBoards();

        assertThat(adapter.polled).containsExactlyInAnyOrder("ok-1", "throws", "ok-2");
        assertPolled("ok-1", BoardHealth.OK);
        assertPolled("throws", BoardHealth.FAILING);
        assertPolled("ok-2", BoardHealth.OK);
    }

    @Test
    void publishesASuccessfulPoll() {
        save("ok", AtsType.LEVER, Instant.now().minusSeconds(1));

        poller.pollDueBoards();

        verify(publisher).publish(argThat(board -> board.id().equals("ok")), argThat(FetchResult::succeeded), any());
    }

    @Test
    void doesNotPublishAFailedPoll() {
        save("failed", AtsType.LEVER, Instant.now().minusSeconds(1));

        poller.pollDueBoards();

        verify(publisher, never()).publish(any(), any(), any());
    }

    @Test
    void aBoardWhoseEventWasNotPublishedIsFailing() {
        save("ok-1", AtsType.LEVER, Instant.now().minusSeconds(2));
        save("ok-2", AtsType.LEVER, Instant.now().minusSeconds(1));
        doThrow(new PublishException("Kafka is down", null))
                .when(publisher)
                .publish(argThat(board -> board != null && board.id().equals("ok-1")), any(), any());

        poller.pollDueBoards();

        assertPolled("ok-1", BoardHealth.FAILING);
        assertPolled("ok-2", BoardHealth.OK);
    }

    private void save(String slug, AtsType adapter, Instant nextPollAt) {
        mongo.insert(new ScheduledBoard(slug, slug, adapter, slug, null, 600, nextPollAt, null, BoardHealth.OK));
    }

    private ScheduledBoard board(String id) {
        return mongo.findById(id, ScheduledBoard.class);
    }

    private void assertPolled(String id, BoardHealth health) {
        ScheduledBoard board = board(id);
        assertThat(board.health()).isEqualTo(health);
        assertThat(board.lastPolledAt()).isBetween(Instant.now().minusSeconds(60), Instant.now());
        assertThat(Duration.between(board.lastPolledAt(), board.nextPollAt())).isEqualTo(Duration.ofSeconds(600));
    }

    /** Stands in for a real hiring system. The slug decides what happens. */
    private static class FakeAdapter implements AtsAdapter {

        private final List<String> polled = new ArrayList<>();

        @Override
        public AtsType type() {
            return AtsType.LEVER;
        }

        @Override
        public FetchResult fetch(Board board) {
            polled.add(board.slug());
            return switch (board.slug()) {
                case "failed" -> FetchResult.failed(500, "HTTP 500");
                case "throws" -> throw new IllegalStateException("a bug in the adapter");
                default -> FetchResult.success(200, null, null, List.of());
            };
        }
    }
}
