package com.grootlabs.hireme.notifier.alert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class LinkPropertiesTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void withoutAnAddressClicksAreNotCounted(String address) {
        assertThat(new LinkProperties(address).countsClicks()).isFalse();
    }

    @Test
    void aSlashAtTheEndIsRemoved() {
        var properties = new LinkProperties("https://hireme.example/");

        assertThat(properties.publicBaseUrl()).isEqualTo("https://hireme.example");
        assertThat(properties.countsClicks()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"hireme.example", "ftp://hireme.example", "https://"})
    void anAddressWithoutHttpIsRefusedAndTheMessageNamesTheSetting(String address) {
        assertThatThrownBy(() -> new LinkProperties(address))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("notifier.links.public-base-url");
    }
}
