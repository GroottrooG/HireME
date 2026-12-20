package com.grootlabs.hireme.notifier.bot;

import com.grootlabs.hireme.notifier.telegram.TelegramApi.Message;
import com.grootlabs.hireme.notifier.telegram.TelegramApi.Update;
import com.grootlabs.hireme.notifier.telegram.TelegramClient;
import com.grootlabs.hireme.notifier.telegram.TelegramException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Fetches what users sent, and answers it. PollingLifecycle calls pollOnce() in a loop. */
@Slf4j
@Component
@RequiredArgsConstructor
class UpdatePoller {

    private final TelegramClient telegram;
    private final CommandHandler handler;

    /**
     * The first update not handled yet. Only in memory: until we ask past an update, Telegram keeps it (for up to 24
     * hours), so after a restart the updates since the last poll come again.
     */
    private long offset;

    /** One long poll: waits for updates, answers each one, and moves the offset past them. */
    void pollOnce() {
        // A failure here gets out: PollingLifecycle waits a little and tries again, from the same offset.
        List<Update> updates = telegram.getUpdates(offset);
        if (!updates.isEmpty()) {
            log.debug("{} updates from Telegram", updates.size());
        }
        for (Update update : updates) {
            Message message = update.message();
            // Only text: a photo or a sticker has none, and is skipped.
            if (message != null && message.text() != null) {
                answer(message);
            }
            // Past every update, also one that failed: otherwise one that always fails would come back for ever and
            // block everything behind it.
            offset = update.updateId() + 1;
        }
    }

    private void answer(Message message) {
        long chatId = message.chat().id();
        // One failure must not stop the others, so both are caught here. Never log the text: it is the user's.
        try {
            telegram.sendMessage(chatId, handler.handle(chatId, message.text()));
        } catch (TelegramException e) {
            // Expected now and then, such as "bot was blocked by the user". One line is enough.
            log.warn("Chat {}: reply not sent: {}", chatId, e.getMessage());
        } catch (RuntimeException e) {
            // MongoDB is down, or a bug: someone has to look, and the stack trace shows where.
            log.error("Chat {}: could not answer", chatId, e);
        }
    }

    long offset() {
        return offset;
    }
}
