package com.grootlabs.hireme.matcher;

import com.grootlabs.hireme.schemas.JobEvent;
import com.grootlabs.hireme.schemas.JobEventType;
import java.time.Instant;
import java.util.List;

/** Makes job events for tests. */
final class Jobs {

    static final Instant NOW = Instant.parse("2026-12-21T10:00:00Z");

    private Jobs() {}

    /** A job at Groww that we first saw at {@link #NOW}. */
    static JobEvent.Builder job(String title, String... locations) {
        return JobEvent.newBuilder()
                .setType(JobEventType.NEW)
                .setFingerprint("print-" + title)
                .setCompanyId("groww.in")
                .setExternalId("1")
                .setTitle(title)
                .setLocations(List.of(locations))
                .setUrl("https://example.com/jobs/1")
                .setFirstSeenAt(NOW);
    }
}
