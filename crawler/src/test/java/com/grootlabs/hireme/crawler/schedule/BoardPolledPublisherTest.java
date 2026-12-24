package com.grootlabs.hireme.crawler.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.grootlabs.hireme.crawler.ats.FetchResult;
import com.grootlabs.hireme.crawler.company.AtsType;
import com.grootlabs.hireme.schemas.BoardPolled;
import com.grootlabs.hireme.schemas.RawJob;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.common.errors.SerializationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;

/** Uses a fake KafkaTemplate, so it needs no Docker and runs in a second. */
class BoardPolledPublisherTest {

    private static final Instant POLLED_AT = Instant.parse("2026-12-19T10:15:30Z");
    private static final RawJob JOB = RawJob.newBuilder()
            .setExternalId("1")
            .setTitle("Java Developer")
            .setLocation("Hyderabad")
            .setUrl("https://acme.example/jobs/1")
            .build();
    private static final FetchResult RESULT = FetchResult.success(200, null, null, List.of(JOB));
    private static final ScheduledBoard BOARD = new ScheduledBoard(
            "acme.example",
            "acme-company",
            AtsType.LEVER,
            "acme",
            null,
            600,
            POLLED_AT,
            null,
            BoardHealth.OK,
            "crawler-a",
            POLLED_AT.plusSeconds(60),
            7L);

    private KafkaTemplate<String, BoardPolled> kafka;
    private BoardPolledPublisher publisher;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void createPublisher() {
        kafka = mock(KafkaTemplate.class);
        publisher = new BoardPolledPublisher(kafka);
    }

    @AfterEach
    void clearInterrupt() {
        Thread.interrupted();
    }

    @Test
    void sendsTheWholePollKeyedByBoardId() {
        when(kafka.send(any(), any(), any())).thenReturn(CompletableFuture.completedFuture(null));

        publisher.publish(BOARD, RESULT, POLLED_AT);

        var sent = ArgumentCaptor.forClass(BoardPolled.class);
        verify(kafka).send(eq("board.polled"), eq("acme.example"), sent.capture());
        BoardPolled event = sent.getValue();
        assertThat(event.getBoardId()).isEqualTo("acme.example");
        assertThat(event.getCompanyId()).isEqualTo("acme-company");
        assertThat(event.getAdapter()).isEqualTo("lever");
        assertThat(event.getPolledAt()).isEqualTo(POLLED_AT);
        assertThat(event.getHttpStatus()).isEqualTo(200);
        assertThat(event.getFencingToken()).isEqualTo(7);
        assertThat(event.getJobs()).containsExactly(JOB);
    }

    @Test
    void reportsAnEventThatKafkaDidNotStore() {
        var cause = new IllegalStateException("the broker said no");
        when(kafka.send(any(), any(), any())).thenReturn(CompletableFuture.failedFuture(cause));

        assertThatThrownBy(() -> publisher.publish(BOARD, RESULT, POLLED_AT))
                .isInstanceOf(PublishException.class)
                .hasMessageContaining("acme.example")
                .hasCause(cause);
    }

    @Test
    void reportsAnEventThatCouldNotBeSentAtAll() {
        var cause = new KafkaException("no broker found");
        when(kafka.send(any(), any(), any())).thenThrow(cause);

        assertThatThrownBy(() -> publisher.publish(BOARD, RESULT, POLLED_AT))
                .isInstanceOf(PublishException.class)
                .hasMessageContaining("acme.example")
                .hasCause(cause);
    }

    @Test
    void reportsAnEventThatCouldNotBeEncoded() {
        var cause = new SerializationException("Schema Registry is down");
        when(kafka.send(any(), any(), any())).thenThrow(cause);

        assertThatThrownBy(() -> publisher.publish(BOARD, RESULT, POLLED_AT))
                .isInstanceOf(PublishException.class)
                .hasMessageContaining("acme.example")
                .hasCause(cause);
    }

    @Test
    void keepsTheSignalToStopWhenInterrupted() {
        when(kafka.send(any(), any(), any())).thenReturn(new CompletableFuture<>());
        Thread.currentThread().interrupt();

        assertThatThrownBy(() -> publisher.publish(BOARD, RESULT, POLLED_AT)).isInstanceOf(PublishException.class);

        assertThat(Thread.currentThread().isInterrupted()).isTrue();
    }
}
