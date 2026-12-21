package com.grootlabs.hireme.notifier.bot;

import com.grootlabs.hireme.notifier.telegram.TelegramApi;
import com.grootlabs.hireme.notifier.telegram.TelegramClient;
import com.grootlabs.hireme.notifier.telegram.TelegramException;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * Runs {@link UpdatePoller#pollOnce()} again and again on its own thread, from start-up to shut-down. Tests switch it
 * off, so that they never call the real Telegram.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "notifier.polling.enabled", matchIfMissing = true)
class PollingLifecycle implements SmartLifecycle {

    private static final Duration PAUSE_AFTER_FAILURE = Duration.ofSeconds(5);

    private final TelegramClient telegram;
    private final UpdatePoller poller;

    private volatile Thread thread;

    @Override
    public void start() {
        // Fails the start-up if the token is wrong, instead of failing quietly at the first message.
        TelegramApi.BotInfo bot = telegram.getMe();
        log.info("Connected to Telegram as @{}", bot.username());
        // Not a daemon, and not virtual (virtual threads are always daemons): with no web server, this thread is what
        // keeps the JVM running. With a daemon thread, the application would stop as soon as start-up ends.
        thread = Thread.ofPlatform().name("telegram-poller").daemon(false).start(this::pollUntilStopped);
    }

    private void pollUntilStopped() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                poller.pollOnce();
            } catch (TelegramException e) {
                if (Thread.currentThread().isInterrupted()) {
                    break; // stop() ended the open poll: shutting down, not a failure
                }
                // Expected now and then: Telegram or the network is down. One line is enough.
                log.warn("{}. Trying again in {} s", e.getMessage(), PAUSE_AFTER_FAILURE.toSeconds());
                pause();
            } catch (RuntimeException e) {
                // Not expected: a bug. The stack trace shows where.
                log.error("Polling Telegram broke. Trying again in {} s", PAUSE_AFTER_FAILURE.toSeconds(), e);
                pause();
            }
        }
        log.info("Stopped polling Telegram");
    }

    private void pause() {
        try {
            Thread.sleep(PAUSE_AFTER_FAILURE);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // ends the loop
        }
    }

    @Override
    public void stop() {
        if (thread != null) {
            thread.interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return thread != null && thread.isAlive();
    }
}
