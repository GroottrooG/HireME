package com.grootlabs.hireme.notifier.telegram;

import java.time.Duration;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * How we reach the Telegram Bot API.
 *
 * @param baseUrl https://api.telegram.org, or a fake Telegram in tests
 * @param botToken from BotFather. Whoever has it controls the bot, so it is a secret.
 * @param requestTimeout the limit for a normal call, such as sending a message
 * @param pollTimeout how long Telegram may hold a getUpdates call open while there is nothing new
 */
@ConfigurationProperties("notifier.telegram")
public record TelegramProperties(String baseUrl, String botToken, Duration requestTimeout, Duration pollTimeout) {

    private static final String PREFIX = "notifier.telegram.";

    /** What BotFather gives: the bot's number, a colon, and letters, digits, "_" or "-". */
    private static final Pattern TOKEN = Pattern.compile("\\d+:[A-Za-z0-9_-]+");

    /** Checks every setting when Spring creates this, so a wrong one stops the start with a clear message. */
    public TelegramProperties {
        requireText(baseUrl, "base-url");
        requireText(botToken, "bot-token"); // the messages name the setting, never its value
        // Not only "is it there": Spring leaves an unset ${TELEGRAM_BOT_TOKEN} as that very text, which is not blank.
        // A token with a stray space or line break from copying would also break the address later.
        if (!TOKEN.matcher(botToken).matches()) {
            throw new IllegalArgumentException(
                    PREFIX + "bot-token is not a bot token. Is TELEGRAM_BOT_TOKEN set where the application runs?");
        }
        requirePositive(requestTimeout, "request-timeout");
        requirePositive(pollTimeout, "poll-timeout");
    }

    /** Shows every setting except the token, because toString ends up in logs and error messages. */
    @Override
    public String toString() {
        return "TelegramProperties[baseUrl=" + baseUrl
                + ", botToken=***"
                + ", requestTimeout=" + requestTimeout
                + ", pollTimeout=" + pollTimeout + "]";
    }

    private static void requireText(String value, String setting) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(PREFIX + setting + " is missing");
        }
    }

    private static void requirePositive(Duration value, String setting) {
        if (value == null || value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException(PREFIX + setting + " must be more than zero, but is " + value);
        }
    }
}
