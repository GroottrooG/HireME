package com.grootlabs.hireme.notifier.alert;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Where the Apply button points.
 *
 * @param publicBaseUrl the api service as a phone sees it, without a "/" at the end. Empty: clicks are not counted.
 */
@ConfigurationProperties("notifier.links")
record LinkProperties(String publicBaseUrl) {

    /** Checks the address when Spring creates this: Telegram would refuse every alert with a broken one. */
    LinkProperties {
        publicBaseUrl = publicBaseUrl == null ? "" : publicBaseUrl.trim();
        if (publicBaseUrl.endsWith("/")) {
            publicBaseUrl = publicBaseUrl.substring(0, publicBaseUrl.length() - 1);
        }
        if (!publicBaseUrl.isEmpty() && !publicBaseUrl.matches("https?://[^/].*")) {
            throw new IllegalArgumentException(
                    "notifier.links.public-base-url must start with http:// or https://, but is " + publicBaseUrl);
        }
    }

    boolean countsClicks() {
        return !publicBaseUrl.isEmpty();
    }
}
