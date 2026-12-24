package com.grootlabs.hireme.api.click;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * One Apply button. The notifier creates the document; we add the last two fields.
 *
 * @param clicks null before the first click, which is why it is not an int
 * @param firstClickedAt null before the first click
 */
@Document("apply_links")
record ApplyLink(@Id String id, String url, Integer clicks, Instant firstClickedAt) {}
