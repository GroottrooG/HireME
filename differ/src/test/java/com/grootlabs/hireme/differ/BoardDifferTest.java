package com.grootlabs.hireme.differ;

import static com.grootlabs.hireme.differ.Polls.MONDAY;
import static com.grootlabs.hireme.differ.Polls.TUESDAY;
import static com.grootlabs.hireme.differ.Polls.openJob;
import static com.grootlabs.hireme.differ.Polls.poll;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Uses a fake store and publisher, so it needs no Docker. */
class BoardDifferTest {

    private final JobStore store = mock(JobStore.class);
    private final JobEventPublisher publisher = mock(JobEventPublisher.class);
    private final BoardDiffer differ = new BoardDiffer(store, publisher);

    @Test
    void publishesTheChangesAndThenSavesThem() {
        Job known = openJob("acme", "1", MONDAY);
        when(store.findByBoard("acme")).thenReturn(List.of(known));

        differ.onBoardPolled(poll("acme", TUESDAY, "2"));

        var changes = new JobChanges(List.of(openJob("acme", "2", TUESDAY)), List.of(known.close()));
        var order = inOrder(publisher, store);
        order.verify(publisher).publish(changes);
        order.verify(store).save(changes);
    }

    @Test
    void aFailedPollClosesNothing() {
        when(store.findByBoard("acme")).thenReturn(List.of(openJob("acme", "1", MONDAY)));

        differ.onBoardPolled(poll("acme", TUESDAY, 503));

        verifyNoInteractions(publisher);
        verify(store, never()).save(any());
    }

    @Test
    void doesNotSaveChangesThatCouldNotBePublished() {
        var problem = new PublishException("Kafka is down", null);
        doThrow(problem).when(publisher).publish(any());

        // The exception must get out: that is how Spring knows that it has to try the event again.
        assertThatThrownBy(() -> differ.onBoardPolled(poll("acme", MONDAY, "1")))
                .isSameAs(problem);

        verify(store, never()).save(any());
    }
}
