package com.grootlabs.hireme.differ;

import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * Remembers which boards have had their first poll, in the MongoDB collection {@code baselines}.
 *
 * <p>Stored jobs alone cannot tell: a board that had no jobs at its first poll has none stored either, and its first
 * real job must still be announced.
 */
@Component
@RequiredArgsConstructor
class BoardBaselines {

    private final MongoTemplate mongo;

    boolean isTaken(String boardId) {
        return mongo.exists(byBoard(boardId), Baseline.class);
    }

    /** Taking the same baseline again changes nothing, because Kafka can hand us the same poll twice. */
    void markTaken(String boardId, Instant polledAt) {
        mongo.upsert(byBoard(boardId), new Update().setOnInsert("takenAt", polledAt), Baseline.class);
    }

    private static Query byBoard(String boardId) {
        return Query.query(Criteria.where("_id").is(boardId));
    }

    /** @param takenAt the time of the board's first poll */
    @Document("baselines")
    record Baseline(@Id String boardId, Instant takenAt) {}
}
