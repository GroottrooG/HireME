package com.grootlabs.hireme.notifier.alert;

import static com.grootlabs.hireme.notifier.alert.Matches.CHAT;
import static com.grootlabs.hireme.notifier.alert.Matches.NOW;
import static com.grootlabs.hireme.notifier.alert.Matches.match;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.grootlabs.hireme.notifier.company.CompanyDirectory;
import com.grootlabs.hireme.notifier.company.KnownCompany;
import com.grootlabs.hireme.notifier.telegram.TelegramClient;
import com.grootlabs.hireme.notifier.telegram.TelegramException;
import com.grootlabs.hireme.schemas.JobMatched;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Uses fakes for Telegram and MongoDB, so it needs no Docker. */
class AlertSenderTest {

    private static final Instant BEFORE_SENDING = NOW.plusSeconds(60);
    private static final Instant AFTER_SENDING = NOW.plusSeconds(62);
    private static final JobMatched MATCH = match().build();
    private static final String LINK = "https://hireme.example/r/abc";

    private final TelegramClient telegram = mock(TelegramClient.class);
    private final CompanyDirectory companies = mock(CompanyDirectory.class);
    private final ApplyLinks applyLinks = mock(ApplyLinks.class);
    private final AlertStore alerts = mock(AlertStore.class);
    private final AlertLatency latency = mock(AlertLatency.class);
    private final Clock clock = mock(Clock.class);
    private final AlertSender sender = new AlertSender(telegram, companies, applyLinks, alerts, latency, clock);

    @BeforeEach
    void knowGrowwAndMoveTheClock() {
        when(companies.find("groww.in")).thenReturn(Optional.of(new KnownCompany("groww.in", "Groww")));
        when(clock.instant()).thenReturn(BEFORE_SENDING, AFTER_SENDING);
        when(applyLinks.linkFor(MATCH, BEFORE_SENDING)).thenReturn(LINK);
    }

    @Test
    void sendsThenSavesTheAlertWithItsLatency() {
        sender.onMatch(MATCH);

        var order = inOrder(telegram, alerts);
        order.verify(telegram).sendWithButton(eq(CHAT), contains("<b>Groww</b>"), eq("Apply"), eq(LINK));
        order.verify(alerts).save(new Alert("555:print-1", CHAT, "print-1", AFTER_SENDING, 62_000));
        verify(latency).record(Duration.ofSeconds(62));
    }

    @Test
    void doesNotSendTheSameAlertTwice() {
        when(alerts.wasSent(CHAT, "print-1")).thenReturn(true);

        sender.onMatch(MATCH);

        verifyNoInteractions(telegram, applyLinks, latency);
        verify(alerts, never()).save(any());
    }

    @Test
    void aFailedSendIsNotSavedAndIsReportedSoThatKafkaTriesAgain() {
        doThrow(new TelegramException("sendMessage: no answer"))
                .when(telegram)
                .sendWithButton(anyLong(), any(), any(), any());

        assertThatThrownBy(() -> sender.onMatch(MATCH)).isInstanceOf(TelegramException.class);

        verify(alerts, never()).save(any());
        verifyNoInteractions(latency);
    }

    @Test
    void anUnknownCompanyIsShownByItsId() {
        when(companies.find("groww.in")).thenReturn(Optional.empty());

        sender.onMatch(MATCH);

        verify(telegram).sendWithButton(eq(CHAT), contains("<b>groww.in</b>"), any(), any());
    }
}
