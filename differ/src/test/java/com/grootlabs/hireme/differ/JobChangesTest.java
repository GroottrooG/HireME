package com.grootlabs.hireme.differ;

import static com.grootlabs.hireme.differ.Polls.MONDAY;
import static com.grootlabs.hireme.differ.Polls.TUESDAY;
import static com.grootlabs.hireme.differ.Polls.openJob;
import static com.grootlabs.hireme.differ.Polls.poll;
import static com.grootlabs.hireme.differ.Polls.postedJob;
import static org.assertj.core.api.Assertions.assertThat;

import com.grootlabs.hireme.schemas.RawJob;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Needs no Docker and no Spring. */
class JobChangesTest {

    @Test
    void everyJobOfAnUnknownBoardIsNew() {
        JobChanges changes = JobChanges.between(List.of(), poll("acme", MONDAY, "1", "2"));

        assertThat(changes.opened()).containsExactly(openJob("acme", "1", MONDAY), openJob("acme", "2", MONDAY));
        assertThat(changes.closed()).isEmpty();
    }

    @Test
    void theSameJobsAgainChangeNothing() {
        var known = List.of(openJob("acme", "1", MONDAY), openJob("acme", "2", MONDAY));

        JobChanges changes = JobChanges.between(known, poll("acme", TUESDAY, "2", "1"));

        assertThat(changes.isEmpty()).isTrue();
    }

    @Test
    void findsTheJobThatCameAndTheJobThatWent() {
        var known = List.of(openJob("acme", "1", MONDAY), openJob("acme", "2", MONDAY));

        JobChanges changes = JobChanges.between(known, poll("acme", TUESDAY, "2", "3"));

        assertThat(changes.opened()).containsExactly(openJob("acme", "3", TUESDAY));
        assertThat(changes.closed())
                .containsExactly(openJob("acme", "1", MONDAY).close());
    }

    @Test
    void aClosedJobIsNotClosedAgain() {
        var known = List.of(openJob("acme", "1", MONDAY).close());

        JobChanges changes = JobChanges.between(known, poll("acme", TUESDAY));

        assertThat(changes.isEmpty()).isTrue();
    }

    @Test
    void aClosedJobThatIsBackKeepsTheTimeWeFirstSawIt() {
        var known = List.of(openJob("acme", "1", MONDAY).close());

        JobChanges changes = JobChanges.between(known, poll("acme", TUESDAY, "1"));

        assertThat(changes.opened()).containsExactly(openJob("acme", "1", MONDAY));
        assertThat(changes.closed()).isEmpty();
    }

    @Test
    void aJobListedTwiceInOnePollIsOpenedOnce() {
        JobChanges changes = JobChanges.between(List.of(), poll("acme", MONDAY, "1", "1"));

        assertThat(changes.opened()).containsExactly(openJob("acme", "1", MONDAY));
    }

    @Test
    void postedSinceKeepsOnlyJobsPostedAtOrAfterTheCutoff() {
        Instant cutoff = MONDAY.minus(Duration.ofHours(1));
        RawJob before = postedJob("before", cutoff.minusSeconds(1));
        RawJob atCutoff = postedJob("at", cutoff);
        RawJob after = postedJob("after", MONDAY);
        RawJob undated = postedJob("undated", null);
        JobChanges changes =
                JobChanges.between(List.of(), poll("acme", MONDAY, List.of(before, atCutoff, after, undated)));

        JobChanges recent = changes.postedSince(cutoff);

        assertThat(recent.opened()).containsExactly(openJob("acme", atCutoff, MONDAY), openJob("acme", after, MONDAY));
        assertThat(recent.closed()).isEmpty();
    }
}
