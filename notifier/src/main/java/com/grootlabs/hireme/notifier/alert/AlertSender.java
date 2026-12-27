package com.grootlabs.hireme.notifier.alert;

import com.grootlabs.hireme.notifier.company.CompanyDirectory;
import com.grootlabs.hireme.notifier.company.KnownCompany;
import com.grootlabs.hireme.notifier.user.Channel;
import com.grootlabs.hireme.notifier.user.User;
import com.grootlabs.hireme.notifier.user.UserStore;
import com.grootlabs.hireme.schemas.JobMatched;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Sends an alert for each match, on every channel the user has, and remembers it. */
@Slf4j
@Component
@RequiredArgsConstructor
class AlertSender {

    static final String MATCHES = "matches";

    private final UserStore users;
    /** Every ChannelSender bean: Spring fills the list, so a new channel needs no change here. */
    private final List<ChannelSender> senders;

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
        // No user id: written before users had their own (KAN-58). Those users were deleted, so nobody waits for it.
        Optional<User> user = Optional.ofNullable(match.getUserId()).flatMap(users::find);
        if (user.isEmpty()) {
            // No exception: trying again would not find them either.
            log.warn("Job {}: skipped, its user does not exist", match.getFingerprint());
            return;
        }

        RuntimeException failure = null;
        for (Channel channel : user.get().channels()) {
            if (!channel.enabled() || !channel.verified()) {
                continue;
            }
            try {
                deliver(user.get().id(), channel, match);
            } catch (RuntimeException e) {
                // The other channels still get their turn.
                log.warn("User {}: {} alert not sent: {}", user.get().id(), channel.type(), e.getMessage());
                if (failure == null) {
                    failure = e;
                }
            }
        }
        if (failure != null) {
            // Must escape, so that Kafka hands us the match again. The channels that worked are stored, and skipped.
            throw failure;
        }
    }

    private void deliver(String userId, Channel channel, JobMatched match) {
        String type = channel.type();
        String jobId = match.getFingerprint();
        Optional<ChannelSender> sender =
                senders.stream().filter(s -> s.type().equals(type)).findFirst();
        if (sender.isEmpty()) {
            log.warn("User {}: nothing delivers {} channels", userId, type);
            return;
        }
        if (alerts.wasSent(userId, jobId, type)) {
            log.debug("User {}: job {} was already sent on {}", userId, jobId, type);
            return;
        }

        // An unknown company is shown by its id: better than no alert.
        String company =
                companies.find(match.getCompanyId()).map(KnownCompany::name).orElse(match.getCompanyId());

        // Send, then save. A crash in between sends the alert twice. Saved first, the crash would lose it: the retry
        // would find it stored and skip it.
        Instant now = clock.instant();
        String link = applyLinks.linkFor(userId, match, now);
        sender.get().send(channel.address(), new JobAlert(match, company, link, now));
        Instant sentAt = clock.instant(); // again, so that the latency includes the sending
        Duration took = Duration.between(match.getFirstSeenAt(), sentAt);
        alerts.save(new Alert(Alert.idOf(userId, jobId, type), userId, jobId, type, sentAt, took.toMillis()));
        latency.record(took);
        log.info(
                "User {}: {} alert sent for job {}, {} ms after we first saw it", userId, type, jobId, took.toMillis());
    }
}
