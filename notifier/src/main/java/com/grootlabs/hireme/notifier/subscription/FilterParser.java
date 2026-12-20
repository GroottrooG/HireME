package com.grootlabs.hireme.notifier.subscription;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Turns what a user typed after a command into a clean list of filter values. Pure code: no MongoDB, no Telegram. */
public final class FilterParser {

    static final int MAX_VALUES = 20;
    static final int MAX_LENGTH = 40;

    /** Typed alone, it removes the filter: any value matches. */
    static final String ANY = "any";

    // Compiled once: String.replaceAll would compile it again on every call.
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private FilterParser() {}

    /**
     * {@code "Java,  Spring   Boot , ,BACKEND"} becomes {@code [java, spring boot, backend]}. {@code "any"} becomes an
     * empty list.
     *
     * @throws InvalidFilterException with a message for the user, if the input cannot be a filter
     */
    public static List<String> parse(String text) {
        // A LinkedHashSet drops repeats and keeps the order the user typed.
        Set<String> values = new LinkedHashSet<>();
        for (String part : (text == null ? "" : text).split(",")) {
            // Locale.ROOT, so that a value is the same on every machine: in Turkish, "I" lower-cases to a dotless "ı".
            String value = SPACES.matcher(part.trim()).replaceAll(" ").toLowerCase(Locale.ROOT);
            if (!value.isEmpty()) {
                values.add(value);
            }
        }

        if (values.isEmpty()) {
            throw new InvalidFilterException("Send at least one value, separated by commas.");
        }
        if (values.contains(ANY)) {
            if (values.size() == 1) {
                return List.of();
            }
            throw new InvalidFilterException("Send \"any\" on its own to remove the filter.");
        }
        // Limits keep one user from storing megabytes, and keep matching fast.
        if (values.size() > MAX_VALUES) {
            throw new InvalidFilterException("At most " + MAX_VALUES + " values, please.");
        }
        for (String value : values) {
            if (value.length() > MAX_LENGTH) {
                throw new InvalidFilterException(
                        "\"" + value + "\" is too long: at most " + MAX_LENGTH + " characters.");
            }
        }
        return List.copyOf(values);
    }
}
