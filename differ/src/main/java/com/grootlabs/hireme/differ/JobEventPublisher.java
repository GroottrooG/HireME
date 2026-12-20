package com.grootlabs.hireme.differ;

import com.grootlabs.hireme.schemas.JobEvent;
import com.grootlabs.hireme.schemas.JobEventType;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/** Tells other services which jobs opened and closed. */
@Component
@RequiredArgsConstructor
class JobEventPublisher {

    static final String NEW_JOBS = "jobs.new";
    static final String CLOSED_JOBS = "jobs.closed";

    private final KafkaTemplate<String, JobEvent> kafka;

    /**
     * Returns once Kafka has stored every event. The key is the fingerprint, so all events of one job stay in order.
     *
     * @throws PublishException if Kafka did not store one of them
     */
    void publish(JobChanges changes) {
        // A first poll can have hundreds of jobs: send them all, then wait once, not after each one.
        List<CompletableFuture<?>> sends =
                new ArrayList<>(changes.opened().size() + changes.closed().size());
        try {
            for (Job job : changes.opened()) {
                sends.add(kafka.send(NEW_JOBS, job.fingerprint(), toEvent(job, JobEventType.NEW)));
            }
            for (Job job : changes.closed()) {
                sends.add(kafka.send(CLOSED_JOBS, job.fingerprint(), toEvent(job, JobEventType.CLOSED)));
            }
            CompletableFuture.allOf(sends.toArray(CompletableFuture[]::new)).get();
        } catch (InterruptedException e) {
            // Keep the signal, so the code that called us also knows it was asked to stop.
            Thread.currentThread().interrupt();
            throw new PublishException("Interrupted while waiting for Kafka", e);
        } catch (ExecutionException e) {
            throw new PublishException("Kafka did not store a job event", e.getCause());
        } catch (KafkaException | org.apache.kafka.common.KafkaException e) {
            // Spring and the Kafka client each have their own. The second is thrown when Schema Registry is down.
            throw new PublishException("Could not send a job event to Kafka", e);
        }
    }

    private static JobEvent toEvent(Job job, JobEventType type) {
        // normalizedTitle and remote stay empty: nothing works them out yet.
        return JobEvent.newBuilder()
                .setType(type)
                .setFingerprint(job.fingerprint())
                .setCompanyId(job.companyId())
                .setExternalId(job.externalId())
                .setTitle(job.title())
                .setLocations(locations(job.location()))
                .setUrl(job.url())
                .setFirstSeenAt(job.firstSeenAt())
                .setPostedAt(job.postedAt())
                .build();
    }

    /** A job has one location, which can be missing or blank: then the list is empty. */
    private static List<String> locations(String location) {
        return location == null || location.isBlank() ? List.of() : List.of(location);
    }
}
