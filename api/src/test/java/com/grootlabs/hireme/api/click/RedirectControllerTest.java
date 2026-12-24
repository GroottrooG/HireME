package com.grootlabs.hireme.api.click;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Real HTTP mapping, with a fake store, so it needs no Docker. */
class RedirectControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");

    private final ClickStore clicks = mock(ClickStore.class);
    private final MockMvc http = MockMvcBuilders.standaloneSetup(
                    new RedirectController(clicks, Clock.fixed(NOW, ZoneOffset.UTC)))
            .build();

    @Test
    void sendsTheUserToTheJobWithoutCaching() throws Exception {
        String job = "https://example.com/jobs/1?gh_jid=42&source=a%20b";
        when(clicks.click("abc", NOW)).thenReturn(Optional.of(job));

        http.perform(get("/r/abc"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", job))
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void anUnknownLinkIsNotFound() throws Exception {
        when(clicks.click("made-up", NOW)).thenReturn(Optional.empty());

        http.perform(get("/r/made-up")).andExpect(status().isNotFound());
    }
}
