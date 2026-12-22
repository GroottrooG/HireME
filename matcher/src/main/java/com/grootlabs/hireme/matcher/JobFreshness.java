package com.grootlabs.hireme.matcher;

import com.grootlabs.hireme.schemas.JobEvent;
import java.time.Duration;
import java.time.Instant;

/**
 * Tells jobs worth an alert from old ones. "New" on jobs.new only means new to us:
 *
 * <ul>
 *   <li>the first poll of a board reports the jobs posted in the hour before it (KAN-57), and their post date comes
 *       from the board, whose clock can be wrong;
 *   <li>a job that closed and came back is reported again, with its old firstSeenAt.
 * </ul>
 */
final class JobFreshness {

    static final Duration MAX_SINCE_SEEN = Duration.ofHours(24);
    static final Duration MAX_SINCE_POSTED = Duration.ofDays(7);

    private JobFreshness() {}

    /** Whether we first saw the job, and the company posted it, recently enough. Exactly at a limit is still fresh. */
    static boolean isFresh(JobEvent job, Instant now) {
        Instant firstSeenCutoff = now.minus(MAX_SINCE_SEEN);
        if (job.getFirstSeenAt() == null || job.getFirstSeenAt().isBefore(firstSeenCutoff)) {
            return false;
        }

        // Check postedAt only when present (null means the board did not specify a post date)
        if (job.getPostedAt() != null) {
            Instant postedCutoff = now.minus(MAX_SINCE_POSTED);
            if (job.getPostedAt().isBefore(postedCutoff)) {
                return false;
            }
        }

        return true;
    }
}
