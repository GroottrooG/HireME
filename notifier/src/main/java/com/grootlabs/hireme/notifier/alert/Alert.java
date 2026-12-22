package com.grootlabs.hireme.notifier.alert;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * An alert that we sent.
 *
 * @param id the user and the job together, so that there is at most one per user and job
 * @param chatId the user
 * @param jobId the job's fingerprint
 * @param latencyMs from when we first saw the job until Telegram accepted the alert
 */
@Document("alerts")
record Alert(@Id String id, long chatId, String jobId, Instant sentAt, long latencyMs) {

    static String idOf(long chatId, String jobId) {
        return chatId + ":" + jobId;
    }
}
