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
        BoardHealth health) {}
