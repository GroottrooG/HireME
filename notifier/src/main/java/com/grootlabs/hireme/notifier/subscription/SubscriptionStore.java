package com.grootlabs.hireme.notifier.subscription;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * Users and their filters, in the MongoDB collections {@code users} and {@code subscriptions}. Every lookup is by
 * {@code _id}, the chat id, which MongoDB always indexes: no other index is needed.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SubscriptionStore {

    private final MongoTemplate mongo;

    /**
     * Signs a user up, or turns their alerts back on. Running it again keeps their filters and the time they signed up:
     * a user who sends /start twice, or comes back after /stop, loses nothing.
     */
    public Subscription start(long chatId, Instant now) {
        // The upsert says whether it created the document, so a sign-up is told apart from someone coming back.
        var signUp = mongo.upsert(byId(chatId), new Update().setOnInsert("createdAt", now), User.class);
        if (signUp.getUpsertedId() != null) {
            log.info("Chat {}: new user", chatId);
        }

        var update = new Update()
                .set("active", true)
                // Only for a new user: someone coming back keeps their filters.
                .setOnInsert(Filter.KEYWORDS.field(), List.of())
                .setOnInsert(Filter.LOCATIONS.field(), List.of())
                .setOnInsert(Filter.COMPANIES.field(), List.of());
        // Updates and returns the document as it is now, in one step, so the reply can show the filters.
        return mongo.findAndModify(
                byId(chatId),
                update,
                FindAndModifyOptions.options().upsert(true).returnNew(true),
                Subscription.class);
    }

    /**
     * Turns alerts off, and keeps the filters.
     *
     * @return empty if the user never sent /start
     */
    public Optional<Subscription> stop(long chatId) {
        return change(chatId, new Update().set("active", false));
    }

    /**
     * Replaces one filter's values. An empty list removes the filter.
     *
     * @return empty if the user never sent /start
     */
    public Optional<Subscription> setFilter(long chatId, Filter filter, List<String> values) {
        return change(chatId, new Update().set(filter.field(), values));
    }

    /** @return empty if the user never sent /start */
    public Optional<Subscription> find(long chatId) {
        return Optional.ofNullable(mongo.findById(chatId, Subscription.class));
    }

    /**
     * Changes an existing subscription. No upsert: someone who never sent /start must not get a subscription by sending
     * /stop or /keywords.
     */
    private Optional<Subscription> change(long chatId, Update update) {
        Subscription changed = mongo.findAndModify(
                byId(chatId), update, FindAndModifyOptions.options().returnNew(true), Subscription.class);
        return Optional.ofNullable(changed); // null when nothing matched
    }

    private static Query byId(long chatId) {
        return Query.query(Criteria.where("_id").is(chatId));
    }
}
