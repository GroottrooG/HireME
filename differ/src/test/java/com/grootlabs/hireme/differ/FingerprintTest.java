package com.grootlabs.hireme.differ;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FingerprintTest {

    @Test
    void isTheSha256OfCompanyAndExternalId() {
        // Made outside Java: printf 'acme:42' | sha256sum
        assertThat(Fingerprint.of("acme", "42"))
                .isEqualTo("5f79aa4314f69fa5526e24f99bdbfe847cb65d298e5d0b8b3e3d85750b830e0d");
    }

    @Test
    void differsBetweenCompanies() {
        assertThat(Fingerprint.of("acme", "42")).isNotEqualTo(Fingerprint.of("other", "42"));
    }
}
