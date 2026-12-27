package com.grootlabs.hireme.notifier.alert;

import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

/** The alerts we sent, in the MongoDB collection {@code alerts}. */
@Component
@RequiredArgsConstructor
class AlertStore {

    private final MongoTemplate mongo;

    boolean wasSent(String userId, String jobId, String channel) {
        return mongo.exists(Query.query(Criteria.where("_id").is(Alert.idOf(userId, jobId, channel))), Alert.class);
    }

    void save(Alert alert) {
        mongo.save(alert);
    }
}
