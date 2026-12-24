package com.grootlabs.hireme.differ;

import com.grootlabs.hireme.schemas.BoardPolled;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Turns each poll of a board into events for the jobs that opened and closed. */
@Slf4j
@Component
@RequiredArgsConstructor
class BoardDiffer {

    static final String BOARD_POLLED = "board.polled";

    /** On a board's first poll, jobs posted this long before the poll are still announced. */
    static final Duration FIRST_POLL_RECENT = Duration.ofHours(1);

    private final JobStore store;
    private final BoardBaselines baselines;
    private final BoardFences fences;
    private final JobEventPublisher publisher;

    /**
     * Called by Spring for every poll, in group "differ" (set in application.yaml). An exception makes Spring try the
     * poll again, as KafkaConfig says, so none is caught here.
     */
    @KafkaListener(topics = BOARD_POLLED)
    void onBoardPolled(BoardPolled poll) {
        // A failed poll has no jobs, and comparing with it would close every job of the board.
        if (poll.getHttpStatus() != 200) {
            log.warn("Board {}: skipped a failed poll (HTTP {})", poll.getBoardId(), poll.getHttpStatus());
            return;
        }

        if (!fences.letsThrough(poll.getBoardId(), poll.getFencingToken())) {
            log.warn("Board {}: skipped stale poll (fencingToken={})", poll.getBoardId(), poll.getFencingToken());
            return;
        }

        List<Job> known = store.findByBoard(poll.getBoardId());
        JobChanges changes = JobChanges.between(known, poll);
        // A board with stored jobs has had its first poll, so only an empty one needs the lookup.
        if (known.isEmpty() && !baselines.isTaken(poll.getBoardId())) {
            takeBaseline(poll, changes);
            return;
        }

        // Publish, then save. After a crash in between, Kafka hands us this poll again and the same events go out
        // twice, which consumers can drop by fingerprint. Saved first, the retry would find no changes, and the
        // events would be lost.
        if (!changes.isEmpty()) {
            publisher.publish(changes);
            store.save(changes);
        }

        log.info(
                "Board {}: {} jobs listed, {} new, {} closed",
                poll.getBoardId(),
                poll.getJobs().size(),
                changes.opened().size(),
                changes.closed().size());
    }

    /**
     * The jobs on a board at its first poll are new to us, not newly posted, so they are stored without an event.
     * Only those the company posted just before the poll are announced.
     *
     * <p>Publish, save the jobs, then mark the baseline. After a crash before the mark, the retry finds the jobs
     * stored, so it announces nothing. Marked first, the retry would announce every job.
     */
    private void takeBaseline(BoardPolled poll, JobChanges changes) {
        // From the poll's time, not the clock's, so that a retry announces the same jobs.
        JobChanges recent = changes.postedSince(poll.getPolledAt().minus(FIRST_POLL_RECENT));
        if (!recent.isEmpty()) {
            publisher.publish(recent);
        }
        store.save(changes);
        baselines.markTaken(poll.getBoardId(), poll.getPolledAt());

        log.info(
                "Board {}: first poll, {} jobs stored without an alert, {} posted in the last hour announced",
                poll.getBoardId(),
                changes.opened().size() - recent.opened().size(),
                recent.opened().size());
    }
}
