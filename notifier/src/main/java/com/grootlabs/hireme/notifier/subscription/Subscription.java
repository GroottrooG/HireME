package com.grootlabs.hireme.notifier.subscription;

import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Which jobs a user wants to hear about. An empty list means no filter on that field: any value matches.
 *
 * @param userId the user's id. One subscription per user, so it is also the document id.
 * @param keywords words to look for in the job title, lower case
 * @param locations where the user wants to work, lower case
 * @param companies company domains, such as {@code groww.in}: the same ids that jobs carry as companyId
 * @param active false after /stop. The filters are kept, so /start brings them back.
 */
@Document("subscriptions")
public record Subscription(
        @Id String userId, List<String> keywords, List<String> locations, List<String> companies, boolean active) {}
