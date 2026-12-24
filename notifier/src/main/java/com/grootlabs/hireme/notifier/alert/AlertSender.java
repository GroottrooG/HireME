package com.grootlabs.hireme.notifier.alert;

import com.grootlabs.hireme.notifier.company.CompanyDirectory;
import com.grootlabs.hireme.notifier.company.KnownCompany;
import com.grootlabs.hireme.notifier.telegram.TelegramClient;
import com.grootlabs.hireme.schemas.JobMatched;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Sends an alert for each match, and remembers it. */
@Slf4j
@Component
@RequiredArgsConstructor
class AlertSender {

    static final String MATCHES = "matches";

    private final TelegramClient telegram;
    private final CompanyDirectory companies;
    private final ApplyLinks applyLinks;
    private final AlertStore alerts;
    private final AlertLatency latency;
    private final Clock clock;

    /**
     * Kafka can hand us the same match twice, so an alert that is stored is not sent again.
     *
     * <p>Known limitation: a crash after sending and before saving sends the alert twice. KAN-28 (P2.6) fixes it.
     */
    @KafkaListener(topics = MATCHES)
    void onMatch(JobMatched match) {
        long chatId = match.getChatId();
        String jobId = match.getFingerprint();
        if (alerts.wasSent(chatId, jobId)) {
            log.debug("Chat {}: job {} was already sent", chatId, jobId);
            return;
        }

        // An unknown company is shown by its id: better than no alert.
        String company =
                companies.find(match.getCompanyId()).map(KnownCompany::name).orElse(match.getCompanyId());

        // Send, then save. A crash in between sends the alert twice. Saved first, the crash would lose it: the retry
        // would find it stored and skip it.
        Instant now = clock.instant();
        String link = applyLinks.linkFor(match, now);
        telegram.sendWithButton(chatId, AlertMessage.html(match, company, now), "Apply", link);
        Instant sentAt = clock.instant(); // again, so that the latency includes the call to Telegram
        Duration took = Duration.between(match.getFirstSeenAt(), sentAt);
        alerts.save(new Alert(Alert.idOf(chatId, jobId), chatId, jobId, sentAt, took.toMillis()));
        latency.record(took);
        log.info("Chat {}: alert sent for job {}, {} ms after we first saw it", chatId, jobId, took.toMillis());
    }
}
