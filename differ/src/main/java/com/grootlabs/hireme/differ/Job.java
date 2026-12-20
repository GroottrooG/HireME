package com.grootlabs.hireme.differ;

import com.grootlabs.hireme.schemas.BoardPolled;
import com.grootlabs.hireme.schemas.RawJob;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A job we have seen on a board.
 *
 * @param fingerprint the document id, so a job is stored only once
 * @param postedAt when the company says it posted the job, or null if the board does not say
 * @param firstSeenAt the time of the poll that first found the job
 */
@Document("jobs")
public record Job(
        @Id String fingerprint,
        String boardId,
        String companyId,
        String externalId,
        String title,
        String location,
        String url,
        Instant postedAt,
        Instant firstSeenAt,
        JobStatus status) {

    /** An open job, as the poll found it. */
    static Job open(BoardPolled poll, RawJob raw, Instant firstSeenAt) {
        return new Job(
                Fingerprint.of(poll.getCompanyId(), raw.getExternalId()),
                poll.getBoardId(),
                poll.getCompanyId(),
                raw.getExternalId(),
                raw.getTitle(),
                raw.getLocation(),
                raw.getUrl(),
                raw.getPostedAt(),
                firstSeenAt,
                JobStatus.OPEN);
    }

    /** The same job, no longer on its board. */
    Job close() {
        return new Job(
                fingerprint,
                boardId,
                companyId,
                externalId,
                title,
                location,
                url,
                postedAt,
                firstSeenAt,
                JobStatus.CLOSED);
    }
}
