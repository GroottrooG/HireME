package com.grootlabs.hireme.notifier.subscription;

import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * What each user wants to hear about, in the MongoDB collection {@code subscriptions}. Every lookup is by {@code _id},
 * the user id, which MongoDB always indexes: no other index is needed.
 */
@Component
@RequiredArgsConstructor
public class SubscriptionStore {

    private final MongoTemplate mongo;

    /**
     * Turns a user's alerts on, for the first time or again. Running it again keeps their filters: a user who sends
     * /start twice, or comes back after /stop, loses nothing.
     */
    public Subscription start(String userId) {

        var update = new Update()
                .set("active", true)
                // Only for a new user: someone coming back keeps their filters.
                .setOnInsert(Filter.KEYWORDS.field(), List.of())
                .setOnInsert(Filter.LOCATIONS.field(), List.of())
                .setOnInsert(Filter.COMPANIES.field(), List.of());
        // Updates and returns the document as it is now, in one step, so the reply can show the filters.
        return mongo.findAndModify(
                byId(userId),
                update,
                FindAndModifyOptions.options().upsert(true).returnNew(true),
                Subscription.class);
    }

    /**
     * Turns alerts off, and keeps the filters.
     *
     * @return empty if the user never sent /start
     */
    public Optional<Subscription> stop(String userId) {
        return change(userId, new Update().set("active", false));
    }

    /**
     * Replaces one filter's values. An empty list removes the filter.
     *
     * @return empty if the user never sent /start
     */
    public Optional<Subscription> setFilter(String userId, Filter filter, List<String> values) {
        return change(userId, new Update().set(filter.field(), values));
    }

    /** @return empty if the user never sent /start */
    public Optional<Subscription> find(String userId) {
        return Optional.ofNullable(mongo.findById(userId, Subscription.class));
    }

    /**
     * Changes an existing subscription. No upsert: someone who never sent /start must not get a subscription by sending
     * /stop or /keywords.
     */
    private Optional<Subscription> change(String userId, Update update) {
        Subscription changed = mongo.findAndModify(
                byId(userId), update, FindAndModifyOptions.options().returnNew(true), Subscription.class);
        return Optional.ofNullable(changed); // null when nothing matched
    }

    private static Query byId(String userId) {
        return Query.query(Criteria.where("_id").is(userId));
    }
}
