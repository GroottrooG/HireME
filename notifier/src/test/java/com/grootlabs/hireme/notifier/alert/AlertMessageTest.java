package com.grootlabs.hireme.notifier.alert;

import static com.grootlabs.hireme.notifier.alert.Matches.NOW;
import static com.grootlabs.hireme.notifier.alert.Matches.match;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AlertMessageTest {

    @Test
    void showsCompanyTitleLocationsAndAge() {
        var match = match().setPostedAt(NOW.minus(Duration.ofMinutes(5))).build();

        assertThat(AlertMessage.html(match, "Groww", NOW)).isEqualTo("""
                <b>Groww</b>
                Java Developer
                Pune, Mumbai
                Posted 5 min ago""");
    }

    @Test
    void leavesOutTheLocationLineWhenThereIsNone() {
        var match = match().setLocations(List.of()).build();

        assertThat(AlertMessage.html(match, "Groww", NOW)).isEqualTo("""
                <b>Groww</b>
                Java Developer
                Posted just now""");
    }

    @Test
    void escapesWhatComesFromTheJobBoard() {
        var match = match().setTitle("R&D <Platform>")
                .setLocations(List.of("Pune & Goa"))
                .build();

        assertThat(AlertMessage.html(match, "A&B", NOW))
                .contains("<b>A&amp;B</b>", "R&amp;D &lt;Platform&gt;", "Pune &amp; Goa");
    }

    @Test
    void saysFoundWhenTheBoardDoesNotSayWhenItWasPosted() {
        var match = match().setPostedAt(null)
                .setFirstSeenAt(NOW.minus(Duration.ofMinutes(5)))
                .build();

        assertThat(AlertMessage.html(match, "Groww", NOW)).endsWith("Found 5 min ago");
    }

    @ParameterizedTest
    @CsvSource({
        "-PT30S, just now",
        "PT59S, just now",
        "PT1M, 1 min ago",
        "PT59M, 59 min ago",
        "PT1H, 1 h ago",
        "PT23H59M, 23 h ago",
        "PT24H, 1 d ago",
        "PT60H, 2 d ago",
    })
    void showsTheAgeInItsLargestUnit(Duration age, String expected) {
        var match = match().setPostedAt(NOW.minus(age)).build();

        assertThat(AlertMessage.html(match, "Groww", NOW)).endsWith("Posted " + expected);
    }
}
