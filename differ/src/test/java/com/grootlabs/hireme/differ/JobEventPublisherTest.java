package com.grootlabs.hireme.differ;

import static com.grootlabs.hireme.differ.Polls.MONDAY;
import static com.grootlabs.hireme.differ.Polls.TUESDAY;
import static com.grootlabs.hireme.differ.Polls.openJob;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.grootlabs.hireme.schemas.JobEvent;
import com.grootlabs.hireme.schemas.JobEventType;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.common.errors.SerializationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;

/** Uses a fake KafkaTemplate, so it needs no Docker. */
class JobEventPublisherTest {

    private static final Job JOB_1 = openJob("acme", "1", MONDAY);
    private static final Job JOB_2 = openJob("acme", "2", MONDAY);
    private static final JobChanges ONE_OF_EACH = new JobChanges(List.of(JOB_1), List.of(JOB_2.close()));

    private KafkaTemplate<String, JobEvent> kafka;
    private JobEventPublisher publisher;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void createPublisher() {
        kafka = mock(KafkaTemplate.class);
        publisher = new JobEventPublisher(kafka);
    }

    @AfterEach
    void clearInterrupt() {
        Thread.interrupted();
    }

    @Test
    void sendsNewAndClosedJobsToTheirTopicsKeyedByFingerprint() {
        when(kafka.send(any(), any(), any())).thenReturn(CompletableFuture.completedFuture(null));

        publisher.publish(ONE_OF_EACH);

        var opened = ArgumentCaptor.forClass(JobEvent.class);
        verify(kafka).send(eq("jobs.new"), eq(JOB_1.fingerprint()), opened.capture());
        assertThat(opened.getValue().getType()).isEqualTo(JobEventType.NEW);
        assertThat(opened.getValue().getFingerprint()).isEqualTo(JOB_1.fingerprint());

        var closed = ArgumentCaptor.forClass(JobEvent.class);
        verify(kafka).send(eq("jobs.closed"), eq(JOB_2.fingerprint()), closed.capture());
        assertThat(closed.getValue().getType()).isEqualTo(JobEventType.CLOSED);
        assertThat(closed.getValue().getFingerprint()).isEqualTo(JOB_2.fingerprint());
    }

    @Test
    void theEventHasEverythingWeKnowAboutTheJob() {
        JobEvent event = eventFor(new Job(
                "print", "acme", "acme-company", "1", "Dev", "Pune", "https://a/1", MONDAY, TUESDAY, JobStatus.OPEN));

        assertThat(event.getCompanyId()).isEqualTo("acme-company");
        assertThat(event.getExternalId()).isEqualTo("1");
        assertThat(event.getTitle()).isEqualTo("Dev");
        assertThat(event.getLocations()).containsExactly("Pune");
        assertThat(event.getUrl()).isEqualTo("https://a/1");
        assertThat(event.getPostedAt()).isEqualTo(MONDAY);
        assertThat(event.getFirstSeenAt()).isEqualTo(TUESDAY);
    }

    @Test
    void aJobWithoutALocationHasAnEmptyList() {
        JobEvent event = eventFor(
                new Job("print", "acme", "acme-company", "1", "Dev", "", "https://a/1", null, MONDAY, JobStatus.OPEN));

        assertThat(event.getLocations()).isEmpty();
    }

    @Test
    void sendsNothingWhenNothingChanged() {
        publisher.publish(new JobChanges(List.of(), List.of()));

        verifyNoInteractions(kafka);
    }

    @Test
    void reportsThatOneOfTheEventsWasNotStored() {
        var cause = new IllegalStateException("the broker said no");
        when(kafka.send(eq("jobs.new"), any(), any())).thenReturn(CompletableFuture.failedFuture(cause));
        when(kafka.send(eq("jobs.closed"), any(), any())).thenReturn(CompletableFuture.completedFuture(null));

        assertThatThrownBy(() -> publisher.publish(ONE_OF_EACH))
                .isInstanceOf(PublishException.class)
                .hasCause(cause);
    }

    /** Spring and the Kafka client each have their own KafkaException. */
    static List<RuntimeException> failuresOfSend() {
        return List.of(new KafkaException("no broker found"), new SerializationException("Schema Registry is down"));
    }

    @ParameterizedTest
    @MethodSource("failuresOfSend")
    void reportsAnEventThatCouldNotBeSentAtAll(RuntimeException cause) {
        when(kafka.send(any(), any(), any())).thenThrow(cause);

        assertThatThrownBy(() -> publisher.publish(ONE_OF_EACH))
                .isInstanceOf(PublishException.class)
                .hasCause(cause);
    }

    @Test
    void keepsTheSignalToStopWhenInterrupted() {
        when(kafka.send(any(), any(), any())).thenReturn(new CompletableFuture<>());
        Thread.currentThread().interrupt();

        assertThatThrownBy(() -> publisher.publish(ONE_OF_EACH)).isInstanceOf(PublishException.class);

        assertThat(Thread.currentThread().isInterrupted()).isTrue();
    }

    private JobEvent eventFor(Job job) {
        when(kafka.send(any(), any(), any())).thenReturn(CompletableFuture.completedFuture(null));
        publisher.publish(new JobChanges(List.of(job), List.of()));
        var sent = ArgumentCaptor.forClass(JobEvent.class);
        verify(kafka).send(any(), any(), sent.capture());
        return sent.getValue();
    }
}
