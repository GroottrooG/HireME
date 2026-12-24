package com.grootlabs.hireme.differ;

import static com.grootlabs.hireme.differ.Polls.MONDAY;
import static com.grootlabs.hireme.differ.Polls.TUESDAY;
import static com.grootlabs.hireme.differ.Polls.openJob;
import static com.grootlabs.hireme.differ.Polls.poll;
import static com.grootlabs.hireme.differ.Polls.postedJob;
import static com.grootlabs.hireme.differ.Polls.withToken;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.grootlabs.hireme.schemas.RawJob;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Uses a fake store, baselines and publisher, so it needs no Docker. */
class BoardDifferTest {

    private final JobStore store = mock(JobStore.class);
    private final BoardBaselines baselines = mock(BoardBaselines.class);
    private final BoardFences fences = mock(BoardFences.class);
    private final JobEventPublisher publisher = mock(JobEventPublisher.class);
    private final BoardDiffer differ = new BoardDiffer(store, baselines, fences, publisher);

    @BeforeEach
    void letEveryPollThrough() {
        when(fences.letsThrough(anyString(), anyLong())).thenReturn(true);
    }

    @Test
    void publishesTheChangesAndThenSavesThem() {
        Job known = openJob("acme", "1", MONDAY);
        when(store.findByBoard("acme")).thenReturn(List.of(known));

        differ.onBoardPolled(poll("acme", TUESDAY, "2"));

        var changes = new JobChanges(List.of(openJob("acme", "2", TUESDAY)), List.of(known.close()));
        var order = inOrder(publisher, store);
        order.verify(publisher).publish(changes);
        order.verify(store).save(changes);
        // Stored jobs already show that the board had its first poll.
        verifyNoInteractions(baselines);
    }

    @Test
    void aFailedPollClosesNothing() {
        when(store.findByBoard("acme")).thenReturn(List.of(openJob("acme", "1", MONDAY)));

        differ.onBoardPolled(poll("acme", TUESDAY, 503));

        verifyNoInteractions(publisher);
        verify(store, never()).save(any());
    }

    @Test
    void aPollFromACrawlerThatLostTheBoardIsIgnored() {
        when(fences.letsThrough("acme", 1)).thenReturn(false);

        // Its old list has no jobs. Used, it would close every job of the board.
        differ.onBoardPolled(withToken(1, poll("acme", TUESDAY)));

        verifyNoInteractions(store, baselines, publisher);
    }

    @Test
    void doesNotSaveChangesThatCouldNotBePublished() {
        when(baselines.isTaken("acme")).thenReturn(true);
        var problem = new PublishException("Kafka is down", null);
        doThrow(problem).when(publisher).publish(any());

        // The exception must get out: that is how Spring knows that it has to try the event again.
        assertThatThrownBy(() -> differ.onBoardPolled(poll("acme", MONDAY, "1")))
                .isSameAs(problem);

        verify(store, never()).save(any());
    }

    @Test
    void theFirstPollStoresTheJobsWithoutPublishingThemAndThenMarksTheBaseline() {
        differ.onBoardPolled(poll("acme", MONDAY, "1", "2"));

        verifyNoInteractions(publisher);
        var order = inOrder(store, baselines);
        order.verify(store)
                .save(new JobChanges(List.of(openJob("acme", "1", MONDAY), openJob("acme", "2", MONDAY)), List.of()));
        // Last: marked before the save, a crash in between would make the retry announce every job.
        order.verify(baselines).markTaken("acme", MONDAY);
    }

    @Test
    void theFirstPollStillAnnouncesJobsPostedInTheLastHour() {
        RawJob recent = postedJob("recent", MONDAY.minus(BoardDiffer.FIRST_POLL_RECENT));
        RawJob older = postedJob("older", MONDAY.minus(Duration.ofHours(2)));

        differ.onBoardPolled(poll("acme", MONDAY, List.of(recent, older)));

        var order = inOrder(publisher, store, baselines);
        order.verify(publisher).publish(new JobChanges(List.of(openJob("acme", recent, MONDAY)), List.of()));
        order.verify(store)
                .save(new JobChanges(
                        List.of(openJob("acme", recent, MONDAY), openJob("acme", older, MONDAY)), List.of()));
        order.verify(baselines).markTaken("acme", MONDAY);
    }

    @Test
    void aBoardThatWasEmptyAtItsFirstPollAnnouncesItsFirstJob() {
        when(baselines.isTaken("acme")).thenReturn(true);

        differ.onBoardPolled(poll("acme", TUESDAY, "1"));

        var changes = new JobChanges(List.of(openJob("acme", "1", TUESDAY)), List.of());
        verify(publisher).publish(changes);
        verify(store).save(changes);
        verify(baselines, never()).markTaken(anyString(), any());
    }

    @Test
    void aFirstPollThatCouldNotBePublishedIsNotMarked() {
        var problem = new PublishException("Kafka is down", null);
        doThrow(problem).when(publisher).publish(any());

        assertThatThrownBy(() -> differ.onBoardPolled(poll("acme", MONDAY, List.of(postedJob("1", MONDAY)))))
                .isSameAs(problem);

        verify(store, never()).save(any());
        verify(baselines, never()).markTaken(anyString(), any());
    }
}
