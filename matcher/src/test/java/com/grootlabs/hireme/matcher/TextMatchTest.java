package com.grootlabs.hireme.matcher;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TextMatchTest {

    @ParameterizedTest
    @CsvSource({
        "Senior Java Developer, java",
        "JAVA, java",
        "Developer (Java/Kotlin), java",
        "Senior Spring Boot Engineer, spring boot",
        "C++ Developer, c++",
        "Engineer - C++, c++",
        "Senior .NET Engineer, .net",
        "SDE-2 Backend, sde",
        "Développeur Java, développeur",
        "DÉVELOPPEUR JAVA, développeur",
    })
    void findsAWholeWord(String text, String word) {
        assertThat(TextMatch.containsWord(text, word)).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
        "JavaScript Developer, java",
        "Java8 Developer, java",
        "Goa Sales Lead, go",
        "Django Engineer, go",
        "Senior Internet Engineer, .net",
        "Spring Cleaner and Boot Maker, spring boot",
        "Développeur, d",
    })
    void doesNotFindPartOfAWord(String text, String word) {
        assertThat(TextMatch.containsWord(text, word)).isFalse();
    }
}
