package com.grootlabs.hireme.crawler.schedule;

import com.grootlabs.hireme.crawler.ats.FetchResult;
import com.grootlabs.hireme.schemas.BoardPolled;
import com.grootlabs.hireme.schemas.EventSchemas;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/** Publishes what a poll found, so that other services can react to it. */
@Component
@RequiredArgsConstructor
class BoardPolledPublisher {

    static final String TOPIC = "board.polled";

    static {
        // Avro only loads event classes that we trust, so this must happen before the first event.
        EventSchemas.trust();
    }

    private final KafkaTemplate<String, BoardPolled> kafka;

    /**
     * Returns once Kafka has stored the event.
     *
     * @throws PublishException if Kafka did not store it
     */
    void publish(ScheduledBoard board, FetchResult result, Instant polledAt) {
        BoardPolled event = toEvent(board, result, polledAt);
        try {
            // The key keeps all events of a board on one partition, so they are read in order.
            kafka.send(TOPIC, board.id(), event).get();
        } catch (InterruptedException e) {
            // Keep the signal, so the code that called us also knows it was asked to stop.
            Thread.currentThread().interrupt();
            throw new PublishException("Interrupted while publishing the event for board " + board.id(), e);
        } catch (ExecutionException e) {
            throw new PublishException("Kafka did not store the event for board " + board.id(), e.getCause());
        } catch (KafkaException | org.apache.kafka.common.KafkaException e) {
            // Spring and the Kafka client each have their own. The second is thrown when Schema Registry is down.
            throw new PublishException("Could not send the event for board " + board.id(), e);
        }
    }

    private static BoardPolled toEvent(ScheduledBoard board, FetchResult result, Instant polledAt) {
        return BoardPolled.newBuilder()
                .setFencingToken(board.fencingToken())
                .setBoardId(board.id())
                .setCompanyId(board.companyId())
                .setAdapter(board.adapter().name().toLowerCase(Locale.ROOT))
                .setPolledAt(polledAt)
                .setHttpStatus(result.httpStatus())
                .setJobs(result.jobs())
                .build();
    }
}
