package com.grootlabs.hireme.notifier.user;

/**
 * One way to reach a user.
 *
 * @param type which sender delivers it, such as {@link #TELEGRAM}. Text and not an enum, so that a new channel is only
 *     a new sender.
 * @param address where to send: a chat id for Telegram, and later an email address for email
 * @param verified true once we know that the address belongs to the user
 * @param enabled false when the user switched this channel off
 */
public record Channel(String type, String address, boolean verified, boolean enabled) {

    public static final String TELEGRAM = "telegram";

    /** Verified from the start: the user wrote to us from this chat. */
    public static Channel telegram(long chatId) {
        return new Channel(TELEGRAM, Long.toString(chatId), true, true);
    }
}
