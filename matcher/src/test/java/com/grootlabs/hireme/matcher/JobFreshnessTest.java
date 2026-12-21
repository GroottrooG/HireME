package com.grootlabs.hireme.matcher;

import static com.grootlabs.hireme.matcher.Jobs.NOW;
import static com.grootlabs.hireme.matcher.Jobs.job;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class JobFreshnessTest {

    @Test
    void aJobSeenAndPostedJustNowIsFresh() {
        assertThat(isFresh(NOW, NOW)).isTrue();
    }

    @Test
    void withoutAPostedTimeOnlyFirstSeenDecides() {
        assertThat(isFresh(NOW, null)).isTrue();
        assertThat(isFresh(NOW.minus(Duration.ofHours(25)), null)).isFalse();
    }

    @Test
    void anOldJobOnABoardWePollForTheFirstTimeIsNotFresh() {
        assertThat(isFresh(NOW, NOW.minus(Duration.ofDays(60)))).isFalse();
    }

    @Test
    void aJobThatClosedAndCameBackIsNotFresh() {
        Instant lastWeek = NOW.minus(Duration.ofDays(6));

        assertThat(isFresh(lastWeek, lastWeek)).isFalse();
    }

    @Test
    void exactlyAtTheLimitsIsStillFresh() {
        Instant oldestSeen = NOW.minus(JobFreshness.MAX_SINCE_SEEN);
        Instant oldestPosted = NOW.minus(JobFreshness.MAX_SINCE_POSTED);

        assertThat(isFresh(oldestSeen, oldestPosted)).isTrue();
        assertThat(isFresh(oldestSeen.minusMillis(1), oldestPosted)).isFalse();
        assertThat(isFresh(oldestSeen, oldestPosted.minusMillis(1))).isFalse();
    }

    private static boolean isFresh(Instant firstSeenAt, Instant postedAt) {
        var job = job("Java Developer").setFirstSeenAt(firstSeenAt).setPostedAt(postedAt);
        return JobFreshness.isFresh(job.build(), NOW);
    }
}
