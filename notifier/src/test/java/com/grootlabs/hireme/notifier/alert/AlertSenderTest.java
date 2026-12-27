package com.grootlabs.hireme.notifier.alert;

import static com.grootlabs.hireme.notifier.alert.Matches.NOW;
import static com.grootlabs.hireme.notifier.alert.Matches.USER;
import static com.grootlabs.hireme.notifier.alert.Matches.match;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Uses fake channels and a fake MongoDB, so it needs no Docker. */
class AlertSenderTest {

    private static final Instant BEFORE_SENDING = NOW.plusSeconds(60);
    private static final Instant AFTER_SENDING = NOW.plusSeconds(62);
    private static final JobMatched MATCH = match().build();
    private static final String LINK = "https://hireme.example/r/abc";
    private static final JobAlert ALERT = new JobAlert(MATCH, "Groww", LINK, BEFORE_SENDING);
    private static final Channel TELEGRAM = Channel.telegram(555);
    private static final Channel EMAIL = new Channel("email", "asha@example.com", true, true);

    private final UserStore users = mock(UserStore.class);
    private final ChannelSender telegram = senderFor("telegram");
    private final ChannelSender email = senderFor("email");
    private final CompanyDirectory companies = mock(CompanyDirectory.class);
    private final ApplyLinks applyLinks = mock(ApplyLinks.class);
    private final AlertStore alerts = mock(AlertStore.class);
    private final AlertLatency latency = mock(AlertLatency.class);
    private final Clock clock = mock(Clock.class);
    private final AlertSender sender =
            new AlertSender(users, List.of(telegram, email), companies, applyLinks, alerts, latency, clock);

    @BeforeEach
    void knowGrowwAndMoveTheClock() {
        when(companies.find("groww.in")).thenReturn(Optional.of(new KnownCompany("groww.in", "Groww")));
        when(clock.instant()).thenReturn(BEFORE_SENDING, AFTER_SENDING);
        when(applyLinks.linkFor(any(), any(), any())).thenReturn(LINK);
        userHas(TELEGRAM);
    }

    @Test
    void sendsThenSavesTheAlertWithItsLatency() {
        sender.onMatch(MATCH);

        var order = inOrder(telegram, alerts);
        order.verify(telegram).send("555", ALERT);
        order.verify(alerts)
                .save(new Alert("user-1:print-1:telegram", USER, "print-1", "telegram", AFTER_SENDING, 62_000));
        verify(applyLinks).linkFor(USER, MATCH, BEFORE_SENDING);
        verify(latency).record(Duration.ofSeconds(62));
    }

    @Test
    void aUserWithoutTelegramGetsTheAlertOnTheirOwnChannel() {
        userHas(EMAIL);

        sender.onMatch(MATCH);

        verify(email).send("asha@example.com", ALERT);
        verify(telegram, never()).send(any(), any());
    }

    @Test
    void sendsOnEveryChannelAndSavesEachOne() {
        userHas(TELEGRAM, EMAIL);

        sender.onMatch(MATCH);

        verify(telegram).send(any(), any());
        verify(email).send(any(), any());
        verify(alerts).save(savedFor("telegram"));
        verify(alerts).save(savedFor("email"));
    }

    @Test
    void doesNotSendTheSameAlertTwice() {
        when(alerts.wasSent(USER, "print-1", "telegram")).thenReturn(true);

        sender.onMatch(MATCH);

        verify(telegram, never()).send(any(), any());
        verify(alerts, never()).save(any());
        verifyNoInteractions(latency);
    }

    @Test
    void aFailedSendIsNotSavedAndIsReportedSoThatKafkaTriesAgain() {
        doThrow(new IllegalStateException("no answer")).when(telegram).send(any(), any());

        assertThatThrownBy(() -> sender.onMatch(MATCH)).hasMessage("no answer");

        verify(alerts, never()).save(any());
        verifyNoInteractions(latency);
    }

    @Test
    void oneFailedChannelDoesNotStopTheOthersAndIsStillReported() {
        userHas(TELEGRAM, EMAIL);
        doThrow(new IllegalStateException("no answer")).when(telegram).send(any(), any());

        assertThatThrownBy(() -> sender.onMatch(MATCH)).hasMessage("no answer");

        verify(email).send(any(), any());
        verify(alerts).save(savedFor("email"));
        verify(alerts, never()).save(savedFor("telegram"));
    }

    @Test
    void theNextTryOnlySendsOnTheChannelThatFailed() {
        userHas(TELEGRAM, EMAIL);
        when(alerts.wasSent(USER, "print-1", "email")).thenReturn(true);

        sender.onMatch(MATCH);

        verify(telegram).send(any(), any());
        verify(email, never()).send(any(), any());
    }

    @Test
    void skipsChannelsThatAreOffOrNotVerified() {
        userHas(new Channel("telegram", "555", true, false), new Channel("email", "asha@example.com", false, true));

        sender.onMatch(MATCH);

        verify(telegram, never()).send(any(), any());
        verify(email, never()).send(any(), any());
        verify(alerts, never()).save(any());
    }

    @Test
    void aChannelThatNobodyDeliversDoesNotStopTheOthers() {
        userHas(new Channel("pigeon", "roof", true, true), TELEGRAM);

        sender.onMatch(MATCH);

        verify(telegram).send(any(), any());
    }

    @Test
    void aMatchFromBeforeUsersHadTheirOwnIdIsSkipped() {
        sender.onMatch(match().setUserId(null).setChatId(555).build());

        verify(telegram, never()).send(any(), any());
        verify(alerts, never()).save(any());
    }

    @Test
    void aMatchForAnUnknownUserIsSkippedAndNotTriedAgain() {
        when(users.find(USER)).thenReturn(Optional.empty());

        sender.onMatch(MATCH); // an exception would make Kafka try it again

        verify(telegram, never()).send(any(), any());
        verify(alerts, never()).save(any());
    }

    @Test
    void anUnknownCompanyIsShownByItsId() {
        when(companies.find("groww.in")).thenReturn(Optional.empty());

        sender.onMatch(MATCH);

        verify(telegram).send("555", new JobAlert(MATCH, "groww.in", LINK, BEFORE_SENDING));
    }

    private void userHas(Channel... channels) {
        when(users.find(USER)).thenReturn(Optional.of(new User(USER, NOW, List.of(channels))));
    }

    private static ChannelSender senderFor(String type) {
        ChannelSender sender = mock(ChannelSender.class);
        when(sender.type()).thenReturn(type);
        return sender;
    }

    /** Any alert for the test user and job on this channel, whatever its time. */
    private static Alert savedFor(String channel) {
        return argThat(alert -> alert != null
                && alert.id().equals("user-1:print-1:" + channel)
                && alert.userId().equals(USER)
                && alert.channel().equals(channel));
    }
}
