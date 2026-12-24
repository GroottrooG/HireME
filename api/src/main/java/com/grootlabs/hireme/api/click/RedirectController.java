package com.grootlabs.hireme.api.click;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Sends a user from the Apply button to the job, and counts the click on the way. */
@RestController
@RequiredArgsConstructor
class RedirectController {

    private final ClickStore clicks;
    private final Clock clock;

    /**
     * Takes an id, never an address: "/r?url=..." would let anyone use our domain to hide a bad link.
     *
     * <p>302 and no-store, because browsers remember a 301, and the next click would never reach us.
     */
    @GetMapping("/r/{id}")
    ResponseEntity<Void> open(@PathVariable String id) {
        return clicks.click(id, clock.instant())
                .map(url -> ResponseEntity.status(HttpStatus.FOUND)
                        .header(HttpHeaders.LOCATION, url)
                        .cacheControl(CacheControl.noStore())
                        .<Void>build())
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
