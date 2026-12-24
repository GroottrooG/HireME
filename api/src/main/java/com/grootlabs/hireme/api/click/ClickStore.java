package com.grootlabs.hireme.api.click;

import java.time.Instant;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/** Finds Apply links and counts their clicks. */
@Component
@RequiredArgsConstructor
class ClickStore {

    private final MongoTemplate mongo;

    /**
     * Counts one click. Finds and updates in one atomic step, so two clicks at once are both counted. No upsert: a
     * made-up id must not create a document.
     *
     * @return the job's address, or empty when there is no such link
     */
    Optional<String> click(String id, Instant now) {
        // $min sets a missing field and never moves a stored time forward, so the first click's time stays.
        var update = new Update().inc("clicks", 1).min("firstClickedAt", now);
        ApplyLink link = mongo.findAndModify(Query.query(Criteria.where("_id").is(id)), update, ApplyLink.class);
        return Optional.ofNullable(link).map(ApplyLink::url);
    }
}
