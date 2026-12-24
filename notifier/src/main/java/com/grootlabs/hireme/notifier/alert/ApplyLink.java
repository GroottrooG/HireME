package com.grootlabs.hireme.notifier.alert;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * One Apply button. We write it; the api service reads {@code url} and adds the click fields to the same document.
 *
 * @param id random, and the only thing in the public link: it must not give away the chat id
 * @param url the job's page
 */
@Document("apply_links")
record ApplyLink(@Id String id, long chatId, String jobId, String url, Instant createdAt) {}
