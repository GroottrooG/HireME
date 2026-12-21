package com.grootlabs.hireme.notifier.alert;

import com.grootlabs.hireme.schemas.JobMatched;
import java.time.Instant;
import java.util.List;

/** Makes matches for tests. */
final class Matches {

    static final Instant NOW = Instant.parse("2026-12-21T10:00:00Z");
    static final long CHAT = 555;

    private Matches() {}

    /** A Java job at Groww, posted and first seen at {@link #NOW}, for user {@link #CHAT}. */
    static JobMatched.Builder match() {
        return JobMatched.newBuilder()
                .setChatId(CHAT)
                .setFingerprint("print-1")
                .setCompanyId("groww.in")
                .setTitle("Java Developer")
                .setLocations(List.of("Pune", "Mumbai"))
                .setUrl("https://example.com/jobs/1")
                .setFirstSeenAt(NOW)
                .setPostedAt(NOW);
    }
}
