package com.grootlabs.hireme.notifier.telegram;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.grootlabs.hireme.notifier.telegram.TelegramApi.BotInfo;
import com.grootlabs.hireme.notifier.telegram.TelegramApi.Chat;
import com.grootlabs.hireme.notifier.telegram.TelegramApi.Message;
import com.grootlabs.hireme.notifier.telegram.TelegramApi.Update;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import tools.jackson.databind.json.JsonMapper;

/** WireMock plays Telegram, so it needs no Docker and no real bot. */
class TelegramClientTest {

    private static final String TOKEN = "123456:test-token";

    @RegisterExtension
    static final WireMockExtension TELEGRAM = WireMockExtension.newInstance().build();

    // Generous for normal calls: the first request on a cold CI runner can take longer than a second. A 300 ms limit
    // here once failed getMeReadsTheBotsName on CI. Tests about timeouts make their own client with a short limit.
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration POLL_TIMEOUT = Duration.ofSeconds(1);

    /** For the tests about timeouts. A reply that is late by whole seconds is clearly late, even on a slow machine. */
    private static final Duration SHORT_TIMEOUT = Duration.ofSeconds(1);

    private final TelegramClient client = clientFor(TELEGRAM.baseUrl(), REQUEST_TIMEOUT, POLL_TIMEOUT);

    @Test
    void getMeReadsTheBotsName() {
        TELEGRAM.stubFor(post(path("getMe")).willReturn(okJson("""
                        {"ok": true, "result": {"id": 42, "is_bot": true, "first_name": "HireMe", "username": "hireme_test_bot"}}
                        """)));

        assertThat(client.getMe()).isEqualTo(new BotInfo(42, "hireme_test_bot"));
    }

    @Test
    void getUpdatesAsksFromTheOffsetAndLetsTelegramWait() {
        TELEGRAM.stubFor(post(path("getUpdates")).willReturn(okJson("""
                        {"ok": true, "result": [
                          {"update_id": 7, "message": {"message_id": 100, "date": 1766300000, "chat": {"id": 555, "type": "private"}, "text": "/start"}},
                          {"update_id": 8, "message": {"message_id": 101, "date": 1766300001, "chat": {"id": 555, "type": "private"}, "sticker": {}}}
                        ]}
                        """)));

        var updates = client.getUpdates(7);

        assertThat(updates)
                .containsExactly(
                        new Update(7, new Message(100, new Chat(555), "/start")),
                        new Update(8, new Message(101, new Chat(555), null)));
        TELEGRAM.verify(postRequestedFor(urlEqualTo(path("getUpdates")))
                .withHeader("Content-Type", equalTo("application/json"))
                .withRequestBody(equalToJson("""
                        {"offset": 7, "timeout": 1, "allowed_updates": ["message"]}
                        """)));
    }

    @Test
    void getUpdatesWaitsLongerThanANormalCall() {
        // Telegram holds the call open while nothing is new. Here 1.5 s: longer than a normal call may take (1 s), but
        // well inside what getUpdates waits (the 2 s poll plus 1 s).
        TELEGRAM.stubFor(post(path("getUpdates"))
                .willReturn(okJson("{\"ok\": true, \"result\": []}").withFixedDelay(1_500)));
        var patient = clientFor(TELEGRAM.baseUrl(), SHORT_TIMEOUT, Duration.ofSeconds(2));

        assertThat(patient.getUpdates(0)).isEmpty();
    }

    @Test
    void sendMessagePostsTheChatAndText() {
        TELEGRAM.stubFor(post(path("sendMessage")).willReturn(okJson("""
                        {"ok": true, "result": {"message_id": 5, "date": 1766300000, "chat": {"id": 555, "type": "private"}, "text": "Hello"}}
                        """)));

        client.sendMessage(555, "Hello\nthere");

        TELEGRAM.verify(postRequestedFor(urlEqualTo(path("sendMessage"))).withRequestBody(equalToJson("""
                        {"chat_id": 555, "text": "Hello\\nthere"}
                        """)));
    }

    @Test
    void sendWithButtonPostsHtmlAndOneLinkButton() {
        TELEGRAM.stubFor(post(path("sendMessage")).willReturn(okJson("""
                        {"ok": true, "result": {"message_id": 5, "date": 1766300000, "chat": {"id": 555, "type": "private"}}}
                        """)));

        client.sendWithButton(555, "<b>Groww</b>", "Apply", "https://example.com/jobs/1");

        TELEGRAM.verify(postRequestedFor(urlEqualTo(path("sendMessage"))).withRequestBody(equalToJson("""
                        {
                          "chat_id": 555,
                          "text": "<b>Groww</b>",
                          "parse_mode": "HTML",
                          "reply_markup": {"inline_keyboard": [[{"text": "Apply", "url": "https://example.com/jobs/1"}]]}
                        }
                        """)));
    }

    @Test
    void aTextTooLongForOneMessageIsSentInParts() {
        // Like /companies with 233 companies: Telegram refused it whole with "message is too long".
        TELEGRAM.stubFor(post(path("sendMessage")).willReturn(okJson("""
                        {"ok": true, "result": {"message_id": 5, "date": 1766300000, "chat": {"id": 555, "type": "private"}}}
                        """)));
        String line = "x".repeat(99) + "\n"; // 100 characters
        String text = line.repeat(50); // 5,000 characters: more than 4,096

        client.sendMessage(555, text);

        var sent = TELEGRAM.findAll(postRequestedFor(urlEqualTo(path("sendMessage"))));
        assertThat(sent).hasSize(2);
        // 40 whole lines fit in 4,096 characters, so the first part ends after line 40.
        TELEGRAM.verify(postRequestedFor(urlEqualTo(path("sendMessage")))
                .withRequestBody(equalToJson("{\"chat_id\": 555, \"text\": \""
                        + line.repeat(40).strip().replace("\n", "\\n") + "\"}")));
    }

    @Test
    void aRefusalSaysWhyInTelegramsWords() {
        TELEGRAM.stubFor(post(path("sendMessage"))
                .willReturn(aResponse()
                        .withStatus(403)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {"ok": false, "error_code": 403, "description": "Forbidden: bot was blocked by the user"}
                                """)));

        assertThatThrownBy(() -> client.sendMessage(555, "Hello"))
                .isInstanceOf(TelegramException.class)
                .hasMessageContaining("sendMessage")
                .hasMessageContaining("bot was blocked by the user");
    }

    @Test
    void anAnswerThatIsNotJsonIsAFailure() {
        TELEGRAM.stubFor(
                post(path("getMe")).willReturn(aResponse().withStatus(502).withBody("<html>Bad Gateway</html>")));

        assertThatThrownBy(client::getMe).isInstanceOf(TelegramException.class).hasMessageContaining("getMe");
    }

    @Test
    void noAnswerInTimeIsAFailure() {
        TELEGRAM.stubFor(post(path("getMe")).willReturn(okJson("{\"ok\": true}").withFixedDelay(3_000)));
        var impatient = clientFor(TELEGRAM.baseUrl(), SHORT_TIMEOUT, POLL_TIMEOUT);

        assertThatThrownBy(impatient::getMe)
                .isInstanceOf(TelegramException.class)
                .hasMessageContaining("getMe");
    }

    @Test
    void anUnreachableTelegramIsAFailure() {
        // Port 1 is reserved, so nothing answers there.
        assertThatThrownBy(() -> clientFor("http://localhost:1").getMe()).isInstanceOf(TelegramException.class);
    }

    @Test
    void noFailureEverShowsTheToken() {
        TELEGRAM.stubFor(post(path("getMe"))
                .willReturn(aResponse()
                        .withStatus(401)
                        .withBody("{\"ok\": false, \"error_code\": 401, \"description\": \"Unauthorized\"}")));

        assertNoTokenIn(catchThrowable(client::getMe));
        assertNoTokenIn(catchThrowable(() -> clientFor("http://localhost:1").getMe()));
        // A space makes the address invalid, and Java's own error message would be the whole address.
        assertNoTokenIn(catchThrowable(() -> clientFor("http://local host").getMe()));
    }

    /** The token must not be in the exception, nor in anything it wraps: a log prints the whole chain. */
    private static void assertNoTokenIn(Throwable failure) {
        assertThat(failure).isInstanceOf(TelegramException.class);
        for (Throwable t = failure; t != null; t = t.getCause()) {
            assertThat(String.valueOf(t.getMessage())).doesNotContain("test-token");
        }
    }

    private static TelegramClient clientFor(String baseUrl) {
        return clientFor(baseUrl, SHORT_TIMEOUT, POLL_TIMEOUT);
    }

    private static TelegramClient clientFor(String baseUrl, Duration requestTimeout, Duration pollTimeout) {
        var properties = new TelegramProperties(baseUrl, TOKEN, requestTimeout, pollTimeout);
        return new TelegramClient(properties, JsonMapper.builder().build());
    }

    private static String path(String method) {
        return "/bot" + TOKEN + "/" + method;
    }
}
