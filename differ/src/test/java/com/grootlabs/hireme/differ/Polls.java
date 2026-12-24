package com.grootlabs.hireme.differ;

import com.grootlabs.hireme.schemas.BoardPolled;
import com.grootlabs.hireme.schemas.RawJob;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/** Makes polls for tests. Board "acme" belongs to company "acme-company". */
final class Polls {

    static final Instant MONDAY = Instant.parse("2026-12-14T10:00:00Z");
    static final Instant TUESDAY = Instant.parse("2026-12-15T10:00:00Z");

    private Polls() {}

    static BoardPolled poll(String boardId, Instant polledAt, String... externalIds) {
        return poll(boardId, polledAt, 200, externalIds);
    }

    static BoardPolled poll(String boardId, Instant polledAt, int httpStatus, String... externalIds) {
        return poll(
                boardId,
                polledAt,
                httpStatus,
                Arrays.stream(externalIds).map(Polls::rawJob).toList());
    }

    /** A poll of jobs made with {@link #postedJob}. */
    static BoardPolled poll(String boardId, Instant polledAt, List<RawJob> jobs) {
        return poll(boardId, polledAt, 200, jobs);
    }

    private static BoardPolled poll(String boardId, Instant polledAt, int httpStatus, List<RawJob> jobs) {
        return BoardPolled.newBuilder()
                .setBoardId(boardId)
                .setCompanyId(boardId + "-company")
                .setAdapter("lever")
                .setPolledAt(polledAt)
                .setHttpStatus(httpStatus)
                .setJobs(jobs)
                .build();
    }

    /** The same poll, from a crawler whose claim had this fencing token. Without it, the token is 0. */
    static BoardPolled withToken(long fencingToken, BoardPolled poll) {
        return BoardPolled.newBuilder(poll).setFencingToken(fencingToken).build();
    }

    /** The open job that a poll of this board finds. */
    static Job openJob(String boardId, String externalId, Instant firstSeenAt) {
        return openJob(boardId, rawJob(externalId), firstSeenAt);
    }

    static Job openJob(String boardId, RawJob raw, Instant firstSeenAt) {
        return Job.open(poll(boardId, firstSeenAt), raw, firstSeenAt);
    }

    /** A job that says when the company posted it. Jobs made by external id alone have no post date. */
    static RawJob postedJob(String externalId, Instant postedAt) {
        return RawJob.newBuilder(rawJob(externalId)).setPostedAt(postedAt).build();
    }

    private static RawJob rawJob(String externalId) {
        return RawJob.newBuilder()
                .setExternalId(externalId)
                .setTitle("Job " + externalId)
                .setLocation("Hyderabad")
                .setUrl("https://acme.example/jobs/" + externalId)
                .build();
    }
}
