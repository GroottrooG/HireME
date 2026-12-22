package com.grootlabs.hireme.differ;

import com.grootlabs.hireme.schemas.BoardPolled;
import com.grootlabs.hireme.schemas.RawJob;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * What changed on a board since we last looked.
 *
 * @param opened jobs that are new, or that were closed and are back
 * @param closed jobs that were open and are gone
 */
record JobChanges(List<Job> opened, List<Job> closed) {

    /**
     * Compares a poll with the jobs we already know. It only compares, and does not touch MongoDB or Kafka.
     *
     * @param known every job we have stored for this board, open and closed
     */
    static JobChanges between(List<Job> known, BoardPolled poll) {
        // By fingerprint, so that each job of the poll is found with one lookup.
        Map<String, Job> knownJobs = known.stream().collect(Collectors.toMap(Job::fingerprint, Function.identity()));

        List<Job> opened = new ArrayList<>();
        Set<String> inPoll = new HashSet<>();
        for (RawJob raw : poll.getJobs()) {
            String fingerprint = Fingerprint.of(poll.getCompanyId(), raw.getExternalId());
            if (!inPoll.add(fingerprint)) {
                continue; // listed twice in this poll: already handled
            }
            Job knownJob = knownJobs.get(fingerprint);
            if (knownJob == null) {
                opened.add(Job.open(poll, raw, poll.getPolledAt()));
            } else if (knownJob.status() == JobStatus.CLOSED) {
                // Back again: the same job, so it keeps the time we first saw it.
                opened.add(Job.open(poll, raw, knownJob.firstSeenAt()));
            }
            // Known and OPEN: nothing changed.
        }

        List<Job> closed = new ArrayList<>();
        for (Job knownJob : known) { // the list, not the map, so the order is stable
            if (knownJob.status() == JobStatus.OPEN && !inPoll.contains(knownJob.fingerprint())) {
                closed.add(knownJob.close());
            }
        }

        return new JobChanges(opened, closed);
    }

    /**
     * The same changes, but only the opened jobs that the company says it posted at or after {@code cutoff}. A job
     * without a post date is left out, because nothing says it is recent.
     */
    JobChanges postedSince(Instant cutoff) {
        List<Job> recent = opened.stream()
                .filter(job -> job.postedAt() != null && !job.postedAt().isBefore(cutoff))
                .toList();
        return new JobChanges(recent, closed);
    }

    boolean isEmpty() {
        return opened.isEmpty() && closed.isEmpty();
    }
}
