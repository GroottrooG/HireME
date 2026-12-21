package com.grootlabs.hireme.notifier.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class MessageSplitterTest {

    @Test
    void aTextThatFitsIsOnePart() {
        assertThat(MessageSplitter.split("Hello\nthere", 20)).containsExactly("Hello\nthere");
    }

    @Test
    void aTextOfExactlyTheLimitIsOnePart() {
        String text = "a".repeat(10);

        assertThat(MessageSplitter.split(text, 10)).containsExactly(text);
    }

    @Test
    void cutsAtTheLastLineBreakThatFits() {
        // "one\ntwo\n" is 8 long, so "three" starts the second part.
        assertThat(MessageSplitter.split("one\ntwo\nthree", 10)).containsExactly("one\ntwo", "three");
    }

    @Test
    void cutsALineLongerThanTheLimitInTheMiddle() {
        assertThat(MessageSplitter.split("abcdefghij", 4)).containsExactly("abcd", "efgh", "ij");
    }

    @Test
    void neverCutsAnEmojiInHalf() {
        // The emoji is two UTF-16 units, at positions 3 and 4: a cut at 4 would split it.
        String text = "abc\uD83D\uDE00def";

        assertThat(MessageSplitter.split(text, 4)).containsExactly("abc", "\uD83D\uDE00de", "f");
    }

    @Test
    void dropsBlankPartsFromEmptyLinesAtACut() {
        assertThat(MessageSplitter.split("one\n\n\n\ntwo", 4)).containsExactly("one", "two");
    }

    @Test
    void aLongListKeepsEveryLineWholeAndInOrder() {
        // Like /companies with 233 companies: far more than one message.
        String list = IntStream.rangeClosed(1, 233)
                .mapToObj(i -> "Company number " + i + " (company" + i + ".example)")
                .collect(Collectors.joining("\n"));

        List<String> parts = MessageSplitter.split(list, MessageSplitter.MAX_LENGTH);

        assertThat(parts).hasSizeGreaterThan(1).allSatisfy(part -> assertThat(part.length())
                .isLessThanOrEqualTo(MessageSplitter.MAX_LENGTH));
        assertThat(String.join("\n", parts)).isEqualTo(list);
    }
}
