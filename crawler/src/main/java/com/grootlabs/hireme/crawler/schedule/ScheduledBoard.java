package com.grootlabs.hireme.crawler.schedule;

import com.grootlabs.hireme.crawler.company.AtsType;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A job board and when to poll it next.
 *
 * @param id the company's domain, so each company has one board
 * @param slug the company's name in its hiring system, or null if the board is found by its address
 * @param boardUrl the board's address, or null if the board is found by its slug
 * @param lastPolledAt null until the first poll
 * @param leaseOwner the crawler that is polling this board now, or null when nobody is
 * @param leaseUntil after this time any crawler may take the board, even if the owner never gave it back
 * @param fencingToken goes up by one with every claim, and never down. Null until the first claim: boards stored
 *     before leases existed have no such field, which is why it is not a long.
 */
@Document("boards")
public record ScheduledBoard(
        @Id String id,
        String companyId,
        AtsType adapter,
        String slug,
        String boardUrl,
        int pollIntervalSec,
        Instant nextPollAt,
        Instant lastPolledAt,
        BoardHealth health,
        String leaseOwner,
        Instant leaseUntil,
        Long fencingToken) {}
