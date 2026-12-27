package com.grootlabs.hireme.notifier.telegram;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * The parts of the Telegram Bot API's JSON that we use. Telegram names fields in snake_case, and adds new fields over
 * time, so every type ignores the fields it does not know.
 *
 * @see <a href="https://core.telegram.org/bots/api">Telegram Bot API</a>
 */
public final class TelegramApi {

    private TelegramApi() {}

    /** Every answer has this shape: {@code ok}, then either {@code result} or the reason it failed. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Response<T>(
            boolean ok,
            T result,
            String description,
            @JsonProperty("error_code") Integer errorCode) {}

    /** Our own bot, from {@code getMe}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BotInfo(long id, String username) {}

    /** Something that happened, from {@code getUpdates}. The id grows by one for each update. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Update(@JsonProperty("update_id") long updateId, Message message) {}

    /** A message. {@code text} is null for a photo, a sticker and the like. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Message(@JsonProperty("message_id") long messageId, Chat chat, String text) {}

    /** For a private chat with the bot, the id is the user's. We store it as the address of their channel. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Chat(long id) {}

    /** The body of {@code sendMessage}. */
    public record SendMessage(@JsonProperty("chat_id") long chatId, String text) {}

    /** The body of {@code sendMessage} for a text with formatting, and with buttons under it. */
    public record SendFormattedMessage(
            @JsonProperty("chat_id") long chatId,
            String text,
            @JsonProperty("parse_mode") String parseMode,
            @JsonProperty("reply_markup") InlineKeyboard replyMarkup) {}

    /** Buttons under a message, as a list of rows. */
    public record InlineKeyboard(
            @JsonProperty("inline_keyboard") List<List<LinkButton>> rows) {}

    /** A button that opens an address. */
    public record LinkButton(String text, String url) {}
}
