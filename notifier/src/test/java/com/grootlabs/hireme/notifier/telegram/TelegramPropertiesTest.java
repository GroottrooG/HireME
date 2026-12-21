package com.grootlabs.hireme.notifier.telegram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Needs no Docker and no Spring. */
class TelegramPropertiesTest {

    private static final String URL = "https://api.telegram.org";
    private static final String TOKEN = "123456:very-secret";
    private static final Duration TEN_SECONDS = Duration.ofSeconds(10);

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void aMissingTokenStopsTheStart(String token) {
        assertThatThrownBy(() -> new TelegramProperties(URL, token, TEN_SECONDS, TEN_SECONDS))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("bot-token");
    }

    @ParameterizedTest
    // An unset variable: Spring keeps the placeholder as text. Then copy-and-paste accidents, and a missing number.
    @ValueSource(strings = {"${TELEGRAM_BOT_TOKEN}", "123456:very secret", "123456:very-secret\n", "very-secret"})
    void somethingThatIsNotATokenStopsTheStartWithoutShowingIt(String token) {
        assertThatThrownBy(() -> new TelegramProperties(URL, token, TEN_SECONDS, TEN_SECONDS))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("TELEGRAM_BOT_TOKEN")
                .message()
                .doesNotContain("secret");
    }

    @ParameterizedTest
    @NullAndEmptySource
    void aMissingAddressStopsTheStart(String url) {
        assertThatThrownBy(() -> new TelegramProperties(url, TOKEN, TEN_SECONDS, TEN_SECONDS))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("base-url");
    }

    @Test
    void aTimeoutMustBeMoreThanZero() {
        assertThatThrownBy(() -> new TelegramProperties(URL, TOKEN, Duration.ZERO, TEN_SECONDS))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("request-timeout");
        assertThatThrownBy(() -> new TelegramProperties(URL, TOKEN, TEN_SECONDS, Duration.ofSeconds(-1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("poll-timeout");
        assertThatThrownBy(() -> new TelegramProperties(URL, TOKEN, null, TEN_SECONDS))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void neverShowsTheToken() {
        var properties = new TelegramProperties(URL, TOKEN, TEN_SECONDS, TEN_SECONDS);

        assertThat(properties.toString()).doesNotContain("very-secret").contains("api.telegram.org", "***");
    }
}
