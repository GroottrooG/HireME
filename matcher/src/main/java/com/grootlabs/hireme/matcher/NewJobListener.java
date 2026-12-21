package com.grootlabs.hireme.matcher;

import com.grootlabs.hireme.schemas.JobEvent;
import java.time.Clock;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Finds the users that each new job fits, and publishes a match for each of them. */
@Slf4j
@Component
@RequiredArgsConstructor
class NewJobListener {

    static final String NEW_JOBS = "jobs.new";

    private final SubscriptionCache subscriptions;
    private final MatchPublisher publisher;
    private final Clock clock;

    @KafkaListener(topics = NEW_JOBS)
    void onNewJob(JobEvent job) {
        // The first poll of a board reports hundreds of old jobs, so this is debug and not info.
        if (!JobFreshness.isFresh(job, clock.instant())) {
            log.debug("Job {}: skipped, not fresh", job.getFingerprint());
            return;
        }

        List<Subscription> matched = subscriptions.active().stream()
                .filter(subscription -> JobMatcher.matches(subscription, job))
                .toList();
        if (matched.isEmpty()) {
            return;
        }

        // An exception must escape: Spring then tries the job again, as MatcherConfig says. Caught here, the job would
        // count as done and its alerts would be lost.
        publisher.publish(job, matched);
        log.info("Job {}: matched {} users", job.getFingerprint(), matched.size());
    }
}
