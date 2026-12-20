package com.grootlabs.hireme.differ;

import com.grootlabs.hireme.schemas.BoardPolled;
import com.grootlabs.hireme.schemas.RawJob;
import java.time.Instant;
import java.util.Arrays;

/** Makes polls for tests. Board "acme" belongs to company "acme-company". */
final class Polls {

    static final Instant MONDAY = Instant.parse("2026-12-14T10:00:00Z");
    static final Instant TUESDAY = Instant.parse("2026-12-15T10:00:00Z");

    private Polls() {}

    static BoardPolled poll(String boardId, Instant polledAt, String... externalIds) {
        return poll(boardId, polledAt, 200, externalIds);
    }

    static BoardPolled poll(String boardId, Instant polledAt, int httpStatus, String... externalIds) {
        return BoardPolled.newBuilder()
                .setBoardId(boardId)
                .setCompanyId(boardId + "-company")
                .setAdapter("lever")
                .setPolledAt(polledAt)
                .setHttpStatus(httpStatus)
                .setJobs(Arrays.stream(externalIds).map(Polls::rawJob).toList())
                .build();
    }

    /** The open job that a poll of this board finds. */
    static Job openJob(String boardId, String externalId, Instant firstSeenAt) {
        return Job.open(poll(boardId, firstSeenAt), rawJob(externalId), firstSeenAt);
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
