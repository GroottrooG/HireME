package com.grootlabs.hireme.notifier.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.grootlabs.hireme.notifier.telegram.TelegramApi.Chat;
import com.grootlabs.hireme.notifier.telegram.TelegramApi.Message;
import com.grootlabs.hireme.notifier.telegram.TelegramApi.Update;
import com.grootlabs.hireme.notifier.telegram.TelegramClient;
import com.grootlabs.hireme.notifier.telegram.TelegramException;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Uses a fake Telegram and handler, so it needs no Docker. */
class UpdatePollerTest {

    private final TelegramClient telegram = mock(TelegramClient.class);
    private final CommandHandler handler = mock(CommandHandler.class);
    private final UpdatePoller poller = new UpdatePoller(telegram, handler);

    @Test
    void answersEveryTextMessage() {
        when(telegram.getUpdates(0)).thenReturn(List.of(text(1, 10, "/start"), text(2, 11, "/settings")));
        when(handler.handle(10, "/start")).thenReturn("welcome");
        when(handler.handle(11, "/settings")).thenReturn("your filters");

        poller.pollOnce();

        verify(telegram).sendMessage(10, "welcome");
        verify(telegram).sendMessage(11, "your filters");
    }

    @Test
    void asksForTheUpdatesAfterTheLastOne() {
        when(telegram.getUpdates(0)).thenReturn(List.of(text(41, 10, "/start"), text(42, 10, "/settings")));
        when(handler.handle(anyLong(), anyString())).thenReturn("ok");

        poller.pollOnce();
        poller.pollOnce();

        assertThat(poller.offset()).isEqualTo(43);
        verify(telegram).getUpdates(43);
    }

    @Test
    void skipsUpdatesWithoutTextButMovesPastThem() {
        when(telegram.getUpdates(0))
                .thenReturn(List.of(new Update(5, new Message(1, new Chat(10), null)), new Update(6, null)));

        poller.pollOnce();

        verify(handler, never()).handle(anyLong(), anyString());
        verify(telegram, never()).sendMessage(anyLong(), anyString());
        assertThat(poller.offset()).isEqualTo(7);
    }

    @Test
    void oneFailedUpdateDoesNotStopTheOthers() {
        when(telegram.getUpdates(0)).thenReturn(List.of(text(1, 10, "/start"), text(2, 11, "/start")));
        when(handler.handle(10, "/start")).thenThrow(new IllegalStateException("MongoDB is down"));
        when(handler.handle(11, "/start")).thenReturn("welcome");

        poller.pollOnce();

        verify(telegram).sendMessage(11, "welcome");
        assertThat(poller.offset()).isEqualTo(3);
    }

    @Test
    void aReplyThatCannotBeSentDoesNotStopTheOthers() {
        when(telegram.getUpdates(0)).thenReturn(List.of(text(1, 10, "/start"), text(2, 11, "/start")));
        when(handler.handle(anyLong(), anyString())).thenReturn("welcome");
        doThrow(new TelegramException("sendMessage refused: Forbidden: bot was blocked by the user"))
                .when(telegram)
                .sendMessage(10, "welcome");

        poller.pollOnce();

        verify(telegram).sendMessage(11, "welcome");
        assertThat(poller.offset()).isEqualTo(3);
    }

    @Test
    void aFailedPollKeepsTheOffsetAndLetsTheFailureOut() {
        when(telegram.getUpdates(0)).thenThrow(new TelegramException("getUpdates: no answer"));

        assertThatThrownBy(poller::pollOnce).isInstanceOf(TelegramException.class);
        assertThat(poller.offset()).isZero();
    }

    @Test
    void nothingNewChangesNothing() {
        when(telegram.getUpdates(0)).thenReturn(List.of());

        poller.pollOnce();

        assertThat(poller.offset()).isZero();
        verify(telegram, never()).sendMessage(anyLong(), anyString());
    }

    private static Update text(long updateId, long chatId, String text) {
        return new Update(updateId, new Message(updateId * 10, new Chat(chatId), text));
    }
}
