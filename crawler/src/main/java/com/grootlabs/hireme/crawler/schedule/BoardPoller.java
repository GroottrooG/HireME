package com.grootlabs.hireme.crawler.schedule;

import com.grootlabs.hireme.crawler.ats.AtsAdapter;
import com.grootlabs.hireme.crawler.ats.Board;
import com.grootlabs.hireme.crawler.ats.FetchResult;
import com.grootlabs.hireme.crawler.company.AtsType;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Polls every board that is due, one after another.
 *
 * <p>Known limitation: run only one crawler. Nothing reserves a board, so two crawlers would both poll it.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class BoardPoller {

    private final MongoTemplate mongo;
    private final Map<AtsType, AtsAdapter> adapters;
    private final BoardPolledPublisher publisher;

    @Scheduled(fixedDelay = 30, timeUnit = TimeUnit.SECONDS)
    void pollDueBoards() {
        List<ScheduledBoard> dueBoards = findDueBoards();
        log.debug("{} boards are due", dueBoards.size());
        for (ScheduledBoard board : dueBoards) {
            try {
                poll(board);
            } catch (RuntimeException e) {
                // The event was not published, or an adapter has a bug. Neither may stop the other boards.
                log.error("Polling {} ({}) broke", board.id(), board.adapter(), e);
                recordPoll(board, BoardHealth.FAILING);
            }
        }
    }

    /** Boards without an adapter are left out, so they wait until we support their hiring system. */
    private List<ScheduledBoard> findDueBoards() {
        var due = Criteria.where("nextPollAt").lte(Instant.now()).and("adapter").in(adapters.keySet());
        return mongo.find(Query.query(due), ScheduledBoard.class);
    }

    private void poll(ScheduledBoard board) {
        long start = System.nanoTime();
        FetchResult result =
                adapters.get(board.adapter()).fetch(new Board(board.companyId(), board.adapter(), board.slug()));
        long millis = Duration.ofNanos(System.nanoTime() - start).toMillis();

        if (result.succeeded()) {
            log.info(
                    "Polled {} ({}): status={} jobs={} time={}ms",
                    board.id(),
                    board.adapter(),
                    result.httpStatus(),
                    result.jobs().size(),
                    millis);
            // Publish first: if it fails, the board must not be recorded as OK.
            publisher.publish(board, result, Instant.now());
            recordPoll(board, BoardHealth.OK);
        } else {
            log.warn(
                    "Polled {} ({}): status={} jobs=0 time={}ms error={}",
                    board.id(),
                    board.adapter(),
                    result.httpStatus(),
                    millis,
                    result.error());
            recordPoll(board, BoardHealth.FAILING);
        }
    }

    /** A failed poll also waits for the next interval, so we do not keep calling a site that is in trouble. */
    private void recordPoll(ScheduledBoard board, BoardHealth health) {
        Instant polledAt = Instant.now();
        var update = new Update()
                .set("lastPolledAt", polledAt)
                .set("nextPollAt", polledAt.plusSeconds(board.pollIntervalSec()))
                .set("health", health);
        mongo.updateFirst(Query.query(Criteria.where("_id").is(board.id())), update, ScheduledBoard.class);
    }
}
