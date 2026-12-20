package com.grootlabs.hireme.notifier.telegram;

/** A call to Telegram failed. The message names the API method, never the address: that holds the bot token. */
public class TelegramException extends RuntimeException {

    public TelegramException(String message) {
        super(message);
    }

    public TelegramException(String message, Throwable cause) {
        super(message, cause);
    }
}
