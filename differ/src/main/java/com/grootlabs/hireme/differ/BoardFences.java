package com.grootlabs.hireme.differ;

import lombok.RequiredArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * Remembers the highest fencing token seen for each board, in the MongoDB collection {@code fences}. A poll with a
 * lower one comes from a crawler that lost the board while it was polling, so its list of jobs is out of date.
 */
@Component
@RequiredArgsConstructor
class BoardFences {

    private final MongoTemplate mongo;

    /**
     * Whether a poll with this token may be used. Remembers the token if it is the highest so far.
     *
     * <p>The same token again is let through: Kafka can hand us a poll twice, and a retry must not be thrown away.
     */
    boolean letsThrough(String boardId, long fencingToken) {
        // max only ever raises the stored number.
        var query = Query.query(Criteria.where("_id").is(boardId));
        var update = new Update().max("lastFencingToken", fencingToken);

        var options = FindAndModifyOptions.options().upsert(true).returnNew(true);

        Fence updated = mongo.findAndModify(query, update, options, Fence.class);

        // What is stored now is the highest token seen, so a lower one does not equal it.
        return updated != null && updated.lastFencingToken() == fencingToken;
    }

    @Document("fences")
    record Fence(@Id String boardId, long lastFencingToken) {}
}
