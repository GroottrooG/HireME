package com.grootlabs.hireme.crawler.schedule;

import com.grootlabs.hireme.crawler.company.AtsType;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * Reserves boards, so that several crawlers can run and each due board is polled by one of them.
 *
 * <p>A lease ends by itself, so a crawler that dies does not keep its board for ever. The price: a crawler that only
 * paused can wake up after its lease ended, while another already has the board. The fencing token tells the two apart.
 */
@Component
@EnableConfigurationProperties(LeaseProperties.class)
@RequiredArgsConstructor
class BoardLeases {

    private final MongoTemplate mongo;
    private final LeaseProperties properties;

    /**
     * Takes the board that has been due the longest, if there is one.
     *
     * @param adapters the hiring systems we can poll. Other boards are left alone.
     * @return the board as it is after the claim, with our new fencing token
     */
    Optional<ScheduledBoard> claimNext(Collection<AtsType> adapters, Instant now) {
        if (adapters == null || adapters.isEmpty()) {
            return Optional.empty();
        }

        // is(null) also matches a missing field: boards that were never claimed, or were released.
        var leaseFree = new Criteria()
                .orOperator(
                        Criteria.where("leaseUntil").is(null),
                        Criteria.where("leaseUntil").lt(now));
        var due = new Criteria()
                .andOperator(
                        Criteria.where("nextPollAt").lte(now),
                        Criteria.where("adapter").in(adapters),
                        leaseFree);

        // Oldest first, so that no board waits for ever.
        var query = Query.query(due).with(Sort.by(Sort.Direction.ASC, "nextPollAt"));

        var update = new Update()
                .set("leaseOwner", properties.owner())
                .set("leaseUntil", now.plus(properties.duration()))
                .inc("fencingToken", 1L);

        // One atomic step, so two crawlers cannot claim the same board. returnNew, or we would get the old token.
        var options = FindAndModifyOptions.options().returnNew(true);
        var claimed = mongo.findAndModify(query, update, options, ScheduledBoard.class);

        // null: nothing is due
        return Optional.ofNullable(claimed);
    }

    /**
     * Gives the board back and schedules its next poll, unless another crawler has claimed it since.
     *
     * @param board as {@link #claimNext} returned it
     * @return false if we had lost the board. Then nothing was changed.
     */
    boolean release(ScheduledBoard board, BoardHealth health, Instant now) {
        // The token, not the owner: this crawler may have lost the board and claimed it again since.
        var query = Query.query(
                Criteria.where("_id").is(board.id()).and("fencingToken").is(board.fencingToken()));

        // The token stays, because it must never go down.
        var update = new Update()
                .set("lastPolledAt", now)
                .set("nextPollAt", now.plusSeconds(board.pollIntervalSec()))
                .set("health", health)
                .unset("leaseOwner")
                .unset("leaseUntil");

        // Nothing matched: another claim took the board over.
        var result = mongo.updateFirst(query, update, ScheduledBoard.class);
        return result.getMatchedCount() == 1;
    }
}
