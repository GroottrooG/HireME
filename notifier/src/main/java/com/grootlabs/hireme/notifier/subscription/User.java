package com.grootlabs.hireme.notifier.subscription;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Someone who started the bot.
 *
 * @param chatId the Telegram chat with them, which is also their user id
 * @param createdAt when they first sent /start. Never changes.
 */
@Document("users")
record User(@Id long chatId, Instant createdAt) {}
