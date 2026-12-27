package com.grootlabs.hireme.notifier.alert;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * An alert that we sent. One for each channel: if one channel fails, only that one is tried again.
 *
 * @param id the user, the job and the channel together, so that there is at most one of each
 * @param userId the user
 * @param jobId the job's fingerprint
 * @param channel the type of the channel it went to, such as "telegram"
 * @param latencyMs from when we first saw the job until the channel accepted the alert
 */
@Document("alerts")
record Alert(@Id String id, String userId, String jobId, String channel, Instant sentAt, long latencyMs) {

    static String idOf(String userId, String jobId, String channel) {
        return userId + ":" + jobId + ":" + channel;
    }
}
