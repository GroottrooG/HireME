package com.grootlabs.hireme.differ;

import com.grootlabs.hireme.schemas.BoardPolled;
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

    private final JobStore store;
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

        List<Job> known = store.findByBoard(poll.getBoardId());
        JobChanges changes = JobChanges.between(known, poll);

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
}
