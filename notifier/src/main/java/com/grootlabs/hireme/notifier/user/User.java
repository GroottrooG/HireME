package com.grootlabs.hireme.notifier.user;

import java.time.Instant;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Someone who gets alerts.
 *
 * @param id random, and ours: it says nothing about how to reach the user
 * @param createdAt when they signed up. Never changes.
 * @param channels the ways to reach them, at most one of each type: a sent alert is remembered per type
 */
@Document("users")
public record User(@Id String id, Instant createdAt, List<Channel> channels) {}
