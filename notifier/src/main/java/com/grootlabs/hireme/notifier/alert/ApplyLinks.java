package com.grootlabs.hireme.notifier.alert;

import com.grootlabs.hireme.schemas.JobMatched;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

/** Makes the address behind each Apply button, in the MongoDB collection {@code apply_links}. */
@Component
@RequiredArgsConstructor
class ApplyLinks {

    private final MongoTemplate mongo;
    private final LinkProperties properties;

    /**
     * Stores the link before returning it, so it works as soon as the alert arrives. A failed send that Kafka tries
     * again leaves an unused link behind, which is harmless: nobody has its address.
     *
     * @param userId who gets the alert
     * @return a link that counts the click, or the job's own address when counting is off
     */
    String linkFor(String userId, JobMatched match, Instant now) {
        if (!properties.countsClicks()) {
            return match.getUrl();
        }
        String id = UUID.randomUUID().toString();
        mongo.insert(new ApplyLink(id, userId, match.getFingerprint(), match.getUrl(), now));
        return properties.publicBaseUrl() + "/r/" + id;
    }
}
