package com.grootlabs.hireme.notifier.bot;

import com.grootlabs.hireme.notifier.company.CompanyDirectory;
import com.grootlabs.hireme.notifier.subscription.Filter;
import com.grootlabs.hireme.notifier.subscription.FilterParser;
import com.grootlabs.hireme.notifier.subscription.InvalidFilterException;
import com.grootlabs.hireme.notifier.subscription.Subscription;
import com.grootlabs.hireme.notifier.subscription.SubscriptionStore;
import com.grootlabs.hireme.notifier.user.Channel;
import com.grootlabs.hireme.notifier.user.User;
import com.grootlabs.hireme.notifier.user.UserStore;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Answers the commands a user sends to the bot. Knows nothing about HTTP: it gets text and returns text. */
@Slf4j
@Component
@RequiredArgsConstructor
class CommandHandler {

    private final SubscriptionStore store;
    private final UserStore users;
    private final CompanyDirectory companies;
    private final Clock clock;

    /**
     * Answers one message. A mistake in the input becomes a helpful reply, never an exception. An exception means that
     * something is broken, such as MongoDB being down.
     *
     * @return the text to send back
     */
    String handle(long chatId, String text) {
        String message = text == null ? "" : text.trim();
        if (!message.startsWith("/")) {
            return Replies.HELP;
        }

        // "/keywords java, spring" -> "keywords" and "java, spring"
        String[] parts = message.substring(1).split("\\s+", 2);
        String argument = parts.length > 1 ? parts[1].trim() : "";
        // "/start@HireMeBot" -> "start": in group chats Telegram adds the bot's name to the command.
        String command = parts[0].split("@", 2)[0].toLowerCase(Locale.ROOT);

        // The command only, never the text: what users type is their data.
        log.debug("Chat {}: /{}", chatId, command);

        return switch (command) {
            case "start" -> start(chatId);
            case "stop" -> stop(chatId);
            case "settings" ->
                orNotStarted(userIdOf(chatId).flatMap(store::find).map(Replies::settings));
            case "keywords" -> setFilter(chatId, Filter.KEYWORDS, argument);
            case "locations" -> setFilter(chatId, Filter.LOCATIONS, argument);
            case "companies" -> companies(chatId, argument);
            default -> Replies.HELP;
        };
    }

    // Turning alerts on and off is rare and matters, so it is logged at info. Filter changes stay at debug.
    private String start(long chatId) {
        User user = users.signUp(Channel.telegram(chatId), clock.instant());
        Subscription subscription = store.start(user.id());
        log.info("Chat {}: alerts on", chatId);
        return Replies.welcome(subscription);
    }

    private String stop(long chatId) {
        Optional<Subscription> stopped = userIdOf(chatId).flatMap(store::stop);
        stopped.ifPresent(subscription -> log.info("Chat {}: alerts off", chatId));
        return orNotStarted(stopped.map(subscription -> Replies.stopped()));
    }

    private String setFilter(long chatId, Filter filter, String argument) {
        try {
            List<String> values = FilterParser.parse(argument);
            return orNotStarted(userIdOf(chatId)
                    .flatMap(userId -> store.setFilter(userId, filter, values))
                    .map(Replies::saved));
        } catch (InvalidFilterException e) {
            return Replies.invalid(e.getMessage(), filter);
        }
    }

    private String companies(long chatId, String argument) {
        if (argument.isEmpty()) {
            // Show what there is to choose from.
            return Replies.companyList(companies.all());
        }

        List<String> names;
        try {
            names = FilterParser.parse(argument);
        } catch (InvalidFilterException e) {
            return Replies.invalid(e.getMessage(), Filter.COMPANIES);
        }

        // Domains, not names: jobs carry the domain as companyId, so the matcher compares directly, and a company
        // that changes its name stays chosen.
        List<String> domains = new ArrayList<>(names.size());
        List<String> unknown = new ArrayList<>();
        for (String name : names) {
            companies.find(name).ifPresentOrElse(company -> domains.add(company.domain()), () -> unknown.add(name));
        }
        if (!unknown.isEmpty()) {
            return Replies.unknownCompanies(unknown); // save nothing: half a list would be confusing
        }
        return orNotStarted(userIdOf(chatId)
                .flatMap(userId -> store.setFilter(userId, Filter.COMPANIES, domains))
                .map(Replies::saved));
    }

    /** Telegram gives us a chat, and the stores want our own user id. Empty if the user never sent /start. */
    private Optional<String> userIdOf(long chatId) {
        return users.findByChannel(Channel.TELEGRAM, Long.toString(chatId)).map(User::id);
    }

    /** An empty Optional means the user never sent /start. */
    private static String orNotStarted(Optional<String> reply) {
        return reply.orElseGet(Replies::notStarted);
    }
}
