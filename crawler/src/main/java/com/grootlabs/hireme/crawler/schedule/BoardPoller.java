package com.grootlabs.hireme.crawler.schedule;

import com.grootlabs.hireme.crawler.ats.AtsAdapter;
import com.grootlabs.hireme.crawler.ats.Board;
import com.grootlabs.hireme.crawler.ats.FetchResult;
import com.grootlabs.hireme.crawler.company.AtsType;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Polls due boards one at a time across crawler instances using {@link BoardLeases}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class BoardPoller {

    private final BoardLeases leases;
    private final Map<AtsType, AtsAdapter> adapters;
    private final BoardPolledPublisher publisher;

    @Scheduled(fixedDelay = 30, timeUnit = TimeUnit.SECONDS)
    void pollDueBoards() {
        int polled = 0;
        while (!Thread.currentThread().isInterrupted()) {
            Optional<ScheduledBoard> claimed = leases.claimNext(adapters.keySet(), Instant.now());
            if (claimed.isEmpty()) {
                break;
            }
            ScheduledBoard board = claimed.get();
            polled++;
            try {
                poll(board);
            } catch (RuntimeException e) {
                // The event was not published, or an adapter has a bug. Neither may stop the other boards.
                log.error("Polling {} ({}) broke", board.id(), board.adapter(), e);
                release(board, BoardHealth.FAILING);
            }
        }
        log.debug("Polled {} due boards", polled);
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
            release(board, BoardHealth.OK);
        } else {
            log.warn(
                    "Polled {} ({}): status={} jobs=0 time={}ms error={}",
                    board.id(),
                    board.adapter(),
                    result.httpStatus(),
                    millis,
                    result.error());
            release(board, BoardHealth.FAILING);
        }
    }

    /** A failed poll also waits for the next interval, so we do not keep calling a site that is in trouble. */
    private void release(ScheduledBoard board, BoardHealth health) {
        if (!leases.release(board, health, Instant.now())) {
            log.warn(
                    "Lost lease for {} ({}) while polling (fencingToken={}); skipping reschedule",
                    board.id(),
                    board.adapter(),
                    board.fencingToken());
        }
    }
}
