package com.grootlabs.hireme.matcher;

import com.grootlabs.hireme.schemas.JobEvent;
import com.grootlabs.hireme.schemas.JobMatched;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/** Tells the notifier which users a job fits. */
@Component
@RequiredArgsConstructor
class MatchPublisher {

    static final String MATCHES = "matches";

    private final KafkaTemplate<String, JobMatched> kafka;

    /**
     * Publishes one event per user, and returns once Kafka has stored them all. The key is the chat id, so one user's
     * alerts stay in order.
     *
     * @throws PublishException if Kafka did not store one of them
     */
    void publish(JobEvent job, List<Subscription> matched) {
        List<CompletableFuture<?>> sends = new ArrayList<>(matched.size());
        try {
            for (Subscription subscription : matched) {
                long chatId = subscription.chatId();
                sends.add(kafka.send(MATCHES, Long.toString(chatId), toEvent(job, chatId)));
            }
            CompletableFuture.allOf(sends.toArray(CompletableFuture[]::new)).get();
        } catch (InterruptedException e) {
            // Keep the signal, so the code that called us also knows it was asked to stop.
            Thread.currentThread().interrupt();
            throw new PublishException("Interrupted while waiting for Kafka", e);
        } catch (ExecutionException e) {
            throw new PublishException("Kafka did not store a match", e.getCause());
        } catch (KafkaException | org.apache.kafka.common.KafkaException e) {
            // Spring and the Kafka client each have their own. The second is thrown when Schema Registry is down.
            throw new PublishException("Could not send a match to Kafka", e);
        }
    }

    private static JobMatched toEvent(JobEvent job, long chatId) {
        return JobMatched.newBuilder()
                .setChatId(chatId)
                .setFingerprint(job.getFingerprint())
                .setCompanyId(job.getCompanyId())
                .setTitle(job.getTitle())
                .setLocations(job.getLocations())
                .setUrl(job.getUrl())
                .setFirstSeenAt(job.getFirstSeenAt())
                .setPostedAt(job.getPostedAt())
                .build();
    }
}
