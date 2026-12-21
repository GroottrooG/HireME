package com.grootlabs.hireme.matcher;

import jakarta.annotation.PostConstruct;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every active subscription, in memory, so that a job does not cost a MongoDB query. A changed filter takes up to one
 * refresh to have an effect.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class SubscriptionCache {

    private final MongoTemplate mongo;

    // Written by the scheduler's thread and read by the Kafka listener's.
    private volatile List<Subscription> active = List.of();

    List<Subscription> active() {
        return active;
    }

    // Also before the listener starts: a job matched against an empty list would be lost.
    @PostConstruct
    @Scheduled(fixedDelayString = "${matcher.subscriptions-refresh}")
    void refresh() {
        // One assignment, so the listener sees the old list or the new one, never half of each. If MongoDB is down,
        // this throws and the old list stays.
        Query query = Query.query(Criteria.where("active").is(true));
        this.active = List.copyOf(mongo.find(query, Subscription.class));
    }
}
