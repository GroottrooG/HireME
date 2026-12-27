package com.grootlabs.hireme.notifier.alert;

import static com.grootlabs.hireme.notifier.alert.Matches.NOW;
import static com.grootlabs.hireme.notifier.alert.Matches.match;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.grootlabs.hireme.notifier.telegram.TelegramClient;
import com.grootlabs.hireme.notifier.telegram.TelegramException;
import org.junit.jupiter.api.Test;

/** Uses a fake Telegram. */
class TelegramSenderTest {

    private static final JobAlert ALERT =
            new JobAlert(match().build(), "Groww", "https://hireme.example/r/abc", NOW.plusSeconds(300));

    private final TelegramClient telegram = mock(TelegramClient.class);
    private final TelegramSender sender = new TelegramSender(telegram);

    @Test
    void deliversTelegramChannels() {
        assertThat(sender.type()).isEqualTo("telegram");
    }

    @Test
    void sendsTheAlertToTheChatWithAnApplyButton() {
        sender.send("555", ALERT);

        verify(telegram).sendWithButton(555, """
                        <b>Groww</b>
                        Java Developer
                        Pune, Mumbai
                        Posted 5 min ago""", "Apply", "https://hireme.example/r/abc");
    }

    @Test
    void aFailureGetsOutSoThatTheAlertIsTriedAgain() {
        doThrow(new TelegramException("sendMessage: no answer"))
                .when(telegram)
                .sendWithButton(anyLong(), any(), any(), any());

        assertThatThrownBy(() -> sender.send("555", ALERT)).isInstanceOf(TelegramException.class);
    }
}
