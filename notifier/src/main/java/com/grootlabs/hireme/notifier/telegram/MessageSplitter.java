package com.grootlabs.hireme.notifier.telegram;

import java.util.ArrayList;
import java.util.List;

/**
 * Cuts a text that is too long for one Telegram message into parts. Pure code: no HTTP.
 *
 * @see <a href="https://core.telegram.org/bots/api#sendmessage">sendMessage: 1-4096 characters</a>
 */
final class MessageSplitter {

    /**
     * Telegram's limit for one message. It counts UTF-16 code units, the same as {@link String#length()}, so an emoji
     * counts as two.
     */
    static final int MAX_LENGTH = 4096;

    private MessageSplitter() {}

    /**
     * Cuts at the last line break that fits, so that a line stays whole: a list of companies is still a list. Only a
     * single line longer than the limit is cut in the middle.
     *
     * @return one part if the text fits, else several, each at most {@code maxLength} long and none blank
     */
    static List<String> split(String text, int maxLength) {
        List<String> parts = new ArrayList<>();
        String rest = text;
        while (rest.length() > maxLength) {
            int cut = rest.lastIndexOf('\n', maxLength);
            int next;
            if (cut > 0) {
                next = cut + 1; // the line break itself is dropped: the next message starts a new line anyway
            } else {
                cut = maxLength;
                // Never cut an emoji (two UTF-16 units) in half: half of one is not a character.
                if (Character.isHighSurrogate(rest.charAt(cut - 1))) {
                    cut--;
                }
                next = cut;
            }
            addIfNotBlank(parts, rest.substring(0, cut));
            rest = rest.substring(next);
        }
        addIfNotBlank(parts, rest);
        // Never nothing: a blank text still goes to Telegram once, which explains the problem better than silence.
        return parts.isEmpty() ? List.of(text) : parts;
    }

    // Telegram refuses a message that is only spaces or line breaks. Line breaks left at the end of a part, where the
    // text had empty lines at a cut, would show as empty space at the bottom of the message.
    private static void addIfNotBlank(List<String> parts, String part) {
        if (!part.isBlank()) {
            parts.add(part.stripTrailing());
        }
    }
}
