package com.grootlabs.hireme.notifier.user;

import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/** Users and how to reach them, in the MongoDB collection {@code users}. */
@Component
@RequiredArgsConstructor
public class UserStore {

    private final MongoTemplate mongo;

    /**
     * Two users must never have the same channel: one of them would get the other's alerts. Only MongoDB can promise
     * that, because two sign-ups can run at the same moment.
     */
    @PostConstruct
    void createIndex() {
        Index channelUniqueIndex = new Index()
                .on("channels.type", Sort.Direction.ASC)
                .on("channels.address", Sort.Direction.ASC)
                .unique()
                .partial(
                        PartialIndexFilter.of(Criteria.where("channels.address").exists(true)));

        mongo.indexOps(User.class).createIndex(channelUniqueIndex);
    }

    /**
     * Signs a user up with their first channel. If a user already has this channel, returns that user unchanged.
     *
     * @return the new or the existing user
     */
    public User signUp(Channel channel, Instant now) {
        Query query = channelQuery(channel.type(), channel.address());

        Update update = new Update()
                .setOnInsert("_id", UUID.randomUUID().toString())
                .setOnInsert("createdAt", now)
                .setOnInsert("channels", List.of(channel));

        FindAndModifyOptions options =
                FindAndModifyOptions.options().upsert(true).returnNew(true);

        try {
            return mongo.findAndModify(query, update, options, User.class);
        } catch (DuplicateKeyException e) {
            return findByChannel(channel.type(), channel.address()).orElseThrow(() -> e);
        }
    }

    /** @return empty if there is no such user */
    public Optional<User> find(String userId) {
        return Optional.ofNullable(mongo.findById(userId, User.class));
    }

    /** @return the user who has this channel, or empty if nobody has */
    public Optional<User> findByChannel(String type, String address) {

        return Optional.ofNullable(mongo.findOne(channelQuery(type, address), User.class));
    }

    /** Asks for the address twice: MongoDB only uses the partial index if the query names its field outside elemMatch. */
    static Query channelQuery(String type, String address) {
        return Query.query(Criteria.where("channels.address")
                .is(address)
                .and("channels")
                .elemMatch(Criteria.where("type").is(type).and("address").is(address)));
    }
}
