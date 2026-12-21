package com.grootlabs.hireme.notifier.subscription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Needs no Docker and no Spring. */
class FilterParserTest {

    @Test
    void splitsTrimsAndLowerCases() {
        assertThat(FilterParser.parse("Java,  Spring Boot , ,BACKEND"))
                .containsExactly("java", "spring boot", "backend");
    }

    @Test
    void squeezesSpacesInsideAValue() {
        assertThat(FilterParser.parse("spring    boot")).containsExactly("spring boot");
    }

    @Test
    void dropsRepeatsAndKeepsTheOrder() {
        assertThat(FilterParser.parse("kotlin, java, Java, JAVA, go")).containsExactly("kotlin", "java", "go");
    }

    @ParameterizedTest
    @ValueSource(strings = {"any", "Any", "  ANY  "})
    void anyAloneRemovesTheFilter(String text) {
        assertThat(FilterParser.parse(text)).isEmpty();
    }

    @Test
    void anyWithOtherValuesIsUnclear() {
        assertThatThrownBy(() -> FilterParser.parse("java, any")).isInstanceOf(InvalidFilterException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", " , ,, "})
    void nothingToSaveIsRefused(String text) {
        assertThatThrownBy(() -> FilterParser.parse(text)).isInstanceOf(InvalidFilterException.class);
    }

    @Test
    void aValueMayBeAtMostFortyCharacters() {
        assertThat(FilterParser.parse("a".repeat(40))).hasSize(1);
        assertThatThrownBy(() -> FilterParser.parse("a".repeat(41)))
                .isInstanceOf(InvalidFilterException.class)
                .hasMessageContaining("40");
    }

    @Test
    void thereMayBeAtMostTwentyValues() {
        assertThat(FilterParser.parse(values(20))).hasSize(20);
        assertThatThrownBy(() -> FilterParser.parse(values(21)))
                .isInstanceOf(InvalidFilterException.class)
                .hasMessageContaining("20");
    }

    @Test
    void lowerCasesTheSameOnEveryMachine() {
        Locale before = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr")); // in Turkish, "I".toLowerCase() is a dotless "ı"
        try {
            assertThat(FilterParser.parse("LINUX, IT")).containsExactly("linux", "it");
        } finally {
            Locale.setDefault(before);
        }
    }

    /** "v1, v2, ..., vN" */
    private static String values(int count) {
        var list = new StringBuilder();
        for (int i = 1; i <= count; i++) {
            list.append(i == 1 ? "" : ", ").append("v").append(i);
        }
        return list.toString();
    }

    @Test
    void keepsUnusualButValidCharacters() {
        assertThat(FilterParser.parse("C++, C#, node.js")).containsExactly("c++", "c#", "node.js");
    }
}
