package com.grootlabs.hireme.notifier.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.grootlabs.hireme.notifier.company.CompanyDirectory;
import com.grootlabs.hireme.notifier.company.KnownCompany;
import com.grootlabs.hireme.notifier.subscription.Filter;
import com.grootlabs.hireme.notifier.subscription.Subscription;
import com.grootlabs.hireme.notifier.subscription.SubscriptionStore;
import com.grootlabs.hireme.notifier.user.Channel;
import com.grootlabs.hireme.notifier.user.User;
import com.grootlabs.hireme.notifier.user.UserStore;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Uses a fake store and company list, so it needs no Docker. */
class CommandHandlerTest {

    private static final long CHAT = 555;
    private static final String USER = "user-1";
    private static final Instant NOW = Instant.parse("2026-12-21T10:00:00Z");
    private static final Subscription FRESH = new Subscription(USER, List.of(), List.of(), List.of(), true);
    private static final KnownCompany GROWW = new KnownCompany("groww.in", "Groww");
    private static final KnownCompany CRED = new KnownCompany("cred.club", "CRED");

    private final SubscriptionStore store = mock(SubscriptionStore.class);
    private final UserStore users = mock(UserStore.class);
    private final CompanyDirectory companies = mock(CompanyDirectory.class);
    private final CommandHandler handler =
            new CommandHandler(store, users, companies, Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void knowTheUserOfThisChat() {
        User user = new User(USER, NOW, List.of(Channel.telegram(CHAT)));
        when(users.signUp(Channel.telegram(CHAT), NOW)).thenReturn(user);
        when(users.findByChannel("telegram", "555")).thenReturn(Optional.of(user));
    }

    @Test
    void startSignsUpAndShowsTheFilters() {
        when(store.start(USER)).thenReturn(FRESH);

        assertThat(handler.handle(CHAT, "/start")).isEqualTo(Replies.welcome(FRESH));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/start@HireMeBot", "/Start", "  /start  "})
    void aCommandMayNameTheBotAndIgnoresCase(String text) {
        when(store.start(USER)).thenReturn(FRESH);

        assertThat(handler.handle(CHAT, text)).isEqualTo(Replies.welcome(FRESH));
    }

    @Test
    void stopTurnsAlertsOff() {
        when(store.stop(USER)).thenReturn(Optional.of(FRESH));

        assertThat(handler.handle(CHAT, "/stop")).isEqualTo(Replies.stopped());
    }

    @Test
    void stopBeforeStartAsksToStart() {
        when(store.stop(USER)).thenReturn(Optional.empty());

        assertThat(handler.handle(CHAT, "/stop")).isEqualTo(Replies.notStarted());
    }

    @Test
    void keywordsAreCleanedAndSaved() {
        var saved = new Subscription(USER, List.of("java", "spring boot"), List.of(), List.of(), true);
        when(store.setFilter(USER, Filter.KEYWORDS, List.of("java", "spring boot")))
                .thenReturn(Optional.of(saved));

        assertThat(handler.handle(CHAT, "/keywords Java,  Spring   Boot")).isEqualTo(Replies.saved(saved));
    }

    @Test
    void locationsAnyRemovesTheFilter() {
        when(store.setFilter(USER, Filter.LOCATIONS, List.of())).thenReturn(Optional.of(FRESH));

        assertThat(handler.handle(CHAT, "/locations any")).isEqualTo(Replies.saved(FRESH));
    }

    @Test
    void badInputExplainsAndSavesNothing() {
        String reply = handler.handle(CHAT, "/keywords  , ,");

        assertThat(reply).contains(Filter.KEYWORDS.example());
        verify(store, never()).setFilter(any(), any(), any());
    }

    @Test
    void aFilterBeforeStartAsksToStart() {
        when(store.setFilter(USER, Filter.KEYWORDS, List.of("java"))).thenReturn(Optional.empty());

        assertThat(handler.handle(CHAT, "/keywords java")).isEqualTo(Replies.notStarted());
    }

    @Test
    void companiesAloneListsThem() {
        when(companies.all()).thenReturn(List.of(CRED, GROWW));

        assertThat(handler.handle(CHAT, "/companies")).isEqualTo(Replies.companyList(List.of(CRED, GROWW)));
    }

    @Test
    void companiesByNameOrDomainAreSavedByDomain() {
        when(companies.find("groww")).thenReturn(Optional.of(GROWW));
        when(companies.find("cred.club")).thenReturn(Optional.of(CRED));
        var saved = new Subscription(USER, List.of(), List.of(), List.of("groww.in", "cred.club"), true);
        when(store.setFilter(USER, Filter.COMPANIES, List.of("groww.in", "cred.club")))
                .thenReturn(Optional.of(saved));

        assertThat(handler.handle(CHAT, "/companies Groww, cred.club")).isEqualTo(Replies.saved(saved));
    }

    @Test
    void anUnknownCompanySavesNothing() {
        when(companies.find("groww")).thenReturn(Optional.of(GROWW));
        when(companies.find("acme")).thenReturn(Optional.empty());

        assertThat(handler.handle(CHAT, "/companies groww, acme")).isEqualTo(Replies.unknownCompanies(List.of("acme")));
        verify(store, never()).setFilter(any(), any(), any());
    }

    @Test
    void companiesAnyRemovesTheFilter() {
        when(store.setFilter(USER, Filter.COMPANIES, List.of())).thenReturn(Optional.of(FRESH));

        assertThat(handler.handle(CHAT, "/companies any")).isEqualTo(Replies.saved(FRESH));
    }

    @Test
    void settingsShowsTheFilters() {
        var subscription = new Subscription(USER, List.of("java"), List.of("pune"), List.of(), false);
        when(store.find(USER)).thenReturn(Optional.of(subscription));

        assertThat(handler.handle(CHAT, "/settings")).isEqualTo(Replies.settings(subscription));
    }

    @Test
    void settingsBeforeStartAsksToStart() {
        when(store.find(USER)).thenReturn(Optional.empty());

        assertThat(handler.handle(CHAT, "/settings")).isEqualTo(Replies.notStarted());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "hello", "/help", "/unknown", "/"})
    void anythingElseGetsHelp(String text) {
        assertThat(handler.handle(CHAT, text)).isEqualTo(Replies.HELP);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/stop", "/settings", "/keywords java", "/locations pune", "/companies any"})
    void aChatWithoutAUserIsAskedToStartAndIsNotSignedUp(String text) {
        when(users.findByChannel("telegram", "555")).thenReturn(Optional.empty());

        assertThat(handler.handle(CHAT, text)).isEqualTo(Replies.notStarted());
        verify(users, never()).signUp(any(), any());
        verifyNoInteractions(store);
    }
}
