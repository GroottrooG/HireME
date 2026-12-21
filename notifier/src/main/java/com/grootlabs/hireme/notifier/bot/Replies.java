package com.grootlabs.hireme.notifier.bot;

import com.grootlabs.hireme.notifier.company.KnownCompany;
import com.grootlabs.hireme.notifier.subscription.Filter;
import com.grootlabs.hireme.notifier.subscription.Subscription;
import java.util.List;
import java.util.stream.Collectors;

/** Every text the bot sends, in one place. Tests compare with these, so a new wording changes one file. */
final class Replies {

    static final String HELP = """
            I send you new jobs from company career pages, minutes after they are posted.

            /start - sign up, or turn alerts back on
            /keywords java, spring boot - words to look for in the job title
            /locations bangalore, remote - where you want to work
            /companies - see the companies, then choose: /companies groww, cred
            /settings - see your filters
            /stop - turn alerts off

            Send "any" to remove a filter, for example /locations any""";

    private Replies() {}

    static String welcome(Subscription subscription) {
        return "Welcome! Alerts are on.\n\n" + settings(subscription)
                + "\n\nNow tell me what you look for, for example " + Filter.KEYWORDS.example();
    }

    static String settings(Subscription subscription) {
        return "Keywords: " + list(subscription.keywords())
                + "\nLocations: " + list(subscription.locations())
                + "\nCompanies: " + list(subscription.companies())
                + "\nAlerts: " + (subscription.active() ? "on" : "off");
    }

    static String saved(Subscription subscription) {
        return "Saved.\n\n" + settings(subscription);
    }

    static String stopped() {
        return "Alerts are off. Your filters are kept: send /start to turn alerts on again.";
    }

    static String notStarted() {
        return "Send /start first.";
    }

    static String invalid(String problem, Filter filter) {
        return problem + "\nFor example: " + filter.example();
    }

    static String companyList(List<KnownCompany> companies) {
        String lines = companies.stream()
                .map(company -> company.name() + " (" + company.domain() + ")")
                .collect(Collectors.joining("\n"));
        return "Companies I watch:\n" + lines + "\n\nChoose with " + Filter.COMPANIES.example();
    }

    static String unknownCompanies(List<String> names) {
        return "I don't know " + String.join(", ", names) + ". Send /companies to see the list.";
    }

    private static String list(List<String> values) {
        return values.isEmpty() ? "any" : String.join(", ", values);
    }
}
