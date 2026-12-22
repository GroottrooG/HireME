package com.grootlabs.hireme.matcher;

import java.util.regex.Pattern;

/** Finds whole words in text. Pure code. */
final class TextMatch {

    private TextMatch() {}

    /**
     * Whether {@code text} has {@code word} as a whole word, ignoring case. "java" is in "Senior Java Developer" but
     * not in "JavaScript Developer". A word can also be a phrase ("spring boot") or have symbols ("c++", ".net").
     */
    static boolean containsWord(String text, String word) {
        if (text == null || word == null || word.isEmpty()) {
            return false;
        }

        // Not \b, which fails for "c++": it needs a letter or digit on one side. \p{L} and \p{N} are the letters and
        // digits of every language, so "é" is part of a word too.
        String regex = "(?<![\\p{L}\\p{N}])" + Pattern.quote(word) + "(?![\\p{L}\\p{N}])";
        // CASE_INSENSITIVE alone only knows a-z: UNICODE_CASE makes "É" equal to "é".
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                .matcher(text)
                .find();
    }
}
