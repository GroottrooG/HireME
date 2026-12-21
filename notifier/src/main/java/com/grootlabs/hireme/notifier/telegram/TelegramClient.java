package com.grootlabs.hireme.notifier.telegram;

import com.grootlabs.hireme.notifier.telegram.TelegramApi.BotInfo;
import com.grootlabs.hireme.notifier.telegram.TelegramApi.Message;
import com.grootlabs.hireme.notifier.telegram.TelegramApi.Response;
import com.grootlabs.hireme.notifier.telegram.TelegramApi.Update;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.type.TypeFactory;

/**
 * Calls the Telegram Bot API over plain HTTP: every call is a JSON POST to {@code <baseUrl>/bot<token>/<method>}.
 *
 * @see <a href="https://core.telegram.org/bots/api#making-requests">Making requests</a>
 */
@Component
public class TelegramClient {

    private final HttpClient http;
    private final JsonMapper json;

    /** Holds the token. Never log it, and never put it in an exception message. */
    private final String apiUrl;

    private final Duration requestTimeout;
    private final Duration pollTimeout;

    // What each method's answer looks like, for Jackson: Response<BotInfo>, Response<List<Update>>, Response<Message>.
    private final JavaType botInfoResponse;
    private final JavaType updatesResponse;
    private final JavaType messageResponse;

    TelegramClient(TelegramProperties properties, JsonMapper json) {
        this.http = HttpClient.newBuilder()
                .connectTimeout(properties.requestTimeout())
                .build();
        this.json = json;
        this.apiUrl = properties.baseUrl() + "/bot" + properties.botToken() + "/";
        this.requestTimeout = properties.requestTimeout();
        this.pollTimeout = properties.pollTimeout();

        TypeFactory types = json.getTypeFactory();
        this.botInfoResponse = types.constructParametricType(Response.class, BotInfo.class);
        this.updatesResponse =
                types.constructParametricType(Response.class, types.constructCollectionType(List.class, Update.class));
        this.messageResponse = types.constructParametricType(Response.class, Message.class);
    }

    /** Who our bot is. A cheap call that proves the token works. */
    public BotInfo getMe() {
        // No parameters, but the body must still be JSON: an empty object.
        return call("getMe", Map.of(), botInfoResponse, requestTimeout);
    }

    /**
     * Waits at Telegram until there is something new, or until the poll timeout ends. This is long polling: one open
     * request instead of asking again and again.
     *
     * @param offset the first update we want. Asking from here also tells Telegram to forget the ones before it.
     */
    public List<Update> getUpdates(long offset) {
        var parameters = Map.of(
                "offset", offset,
                // Telegram holds the request open this long when nothing is new.
                "timeout", pollTimeout.toSeconds(),
                // Only messages: no edits, reactions and so on.
                "allowed_updates", List.of("message"));
        // Telegram may hold the call for the whole poll timeout, so we wait that long plus a normal call's time.
        // With requestTimeout alone, every quiet poll would end as a timeout after 10 s.
        return call("getUpdates", parameters, updatesResponse, pollTimeout.plus(requestTimeout));
    }

    /**
     * Sends a plain text message to a chat. A text longer than Telegram allows (4096 characters) is sent as several
     * messages, cut between lines. If one part fails, the rest are not sent: they would make no sense alone.
     */
    public void sendMessage(long chatId, String text) {
        for (String part : MessageSplitter.split(text, MessageSplitter.MAX_LENGTH)) {
            // Telegram answers with the message it sent. We do not need it, but call() still checks that ok is true.
            call("sendMessage", new TelegramApi.SendMessage(chatId, part), messageResponse, requestTimeout);
        }
    }

    /**
     * Sends one message in Telegram's HTML, with a button under it that opens a link. It is not split like a plain
     * text: a cut inside a tag would break it.
     */
    public void sendWithButton(long chatId, String html, String buttonText, String url) {
        // One row with one button.
        var keyboard = new TelegramApi.InlineKeyboard(List.of(List.of(new TelegramApi.LinkButton(buttonText, url))));
        var message = new TelegramApi.SendFormattedMessage(chatId, html, "HTML", keyboard);
        call("sendMessage", message, messageResponse, requestTimeout);
    }

    /**
     * Sends one Bot API call and returns its result.
     *
     * @throws TelegramException if Telegram cannot be reached, does not answer in time, or refuses the call
     */
    private <T> T call(String method, Object body, JavaType responseType, Duration timeout) {
        URI address;
        try {
            address = URI.create(apiUrl + method);
        } catch (IllegalArgumentException e) {
            // Its message is the whole address, token included: never pass it on.
            throw new TelegramException(method + ": the Telegram address is not valid; check base-url and bot-token");
        }
        HttpRequest request = HttpRequest.newBuilder(address)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .timeout(timeout)
                .build();

        String responseBody;
        try {
            responseBody =
                    http.send(request, HttpResponse.BodyHandlers.ofString()).body();
        } catch (InterruptedException e) {
            // Keep the signal: PollingLifecycle stops on it.
            Thread.currentThread().interrupt();
            throw new TelegramException(method + ": interrupted");
        } catch (IOException e) {
            // Only the kind of failure, such as HttpTimeoutException or ConnectException, and not the cause itself:
            // we do not control the text of other code's exceptions, and the address holds the token.
            throw new TelegramException(
                    method + ": no answer from Telegram (" + e.getClass().getSimpleName() + ")");
        }

        Response<T> response;
        try {
            response = json.readValue(responseBody, responseType);
        } catch (JacksonException e) {
            // Not JSON at all, such as a proxy's HTML error page.
            throw new TelegramException(method + ": the answer is not Telegram's JSON");
        }
        // On a refusal the HTTP status is 4xx, but the JSON's description says more than the status.
        if (response == null || !response.ok()) {
            String reason = response == null ? "empty answer" : response.description();
            throw new TelegramException(method + " refused: " + reason);
        }
        return response.result();
    }
}
