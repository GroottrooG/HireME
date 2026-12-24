package com.grootlabs.hireme.notifier.alert;

import static com.grootlabs.hireme.notifier.alert.Matches.CHAT;
import static com.grootlabs.hireme.notifier.alert.Matches.NOW;
import static com.grootlabs.hireme.notifier.alert.Matches.match;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.grootlabs.hireme.schemas.JobMatched;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;

/** Uses a fake MongoDB, so it needs no Docker. */
class ApplyLinksTest {

    private static final JobMatched MATCH = match().build();

    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final ApplyLinks links = new ApplyLinks(mongo, new LinkProperties("https://hireme.example"));

    @Test
    void withCountingOffTheLinkIsTheJobItselfAndNothingIsStored() {
        var off = new ApplyLinks(mongo, new LinkProperties(""));

        assertThat(off.linkFor(MATCH, NOW)).isEqualTo("https://example.com/jobs/1");
        verifyNoInteractions(mongo);
    }

    @Test
    void storesTheLinkAndReturnsItsPublicAddress() {
        String address = links.linkFor(MATCH, NOW);

        var captor = ArgumentCaptor.forClass(ApplyLink.class);
        verify(mongo).insert(captor.capture());
        ApplyLink stored = captor.getValue();
        assertThat(stored).isEqualTo(new ApplyLink(stored.id(), CHAT, "print-1", "https://example.com/jobs/1", NOW));
        assertThat(address).isEqualTo("https://hireme.example/r/" + stored.id());
    }

    @Test
    void theAddressIsRandomAndNotMadeFromTheChatOrTheJob() {
        // The same match twice gives two addresses, so nobody can work one out from a chat id and a job. Looking for
        // "555" in the address would fail now and then: a random id can contain it by chance.
        assertThat(links.linkFor(MATCH, NOW)).isNotEqualTo(links.linkFor(MATCH, NOW));
    }
}
