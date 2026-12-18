package com.grootlabs.hireme.schemas;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import org.apache.avro.io.DecoderFactory;
import org.apache.avro.io.EncoderFactory;
import org.apache.avro.specific.SpecificDatumReader;
import org.apache.avro.specific.SpecificDatumWriter;
import org.apache.avro.specific.SpecificRecordBase;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class EventSchemaRoundTripTest {

    private static final Instant NOW = Instant.parse("2026-12-19T10:15:30.123Z");

    @BeforeAll
    static void trustEventClasses() {
        EventSchemas.trust();
    }

    @Test
    void boardPolledSurvivesARoundTrip() throws IOException {
        RawJob full = RawJob.newBuilder()
                .setExternalId("123")
                .setTitle("Java Developer")
                .setLocation("Hyderabad")
                .setUrl("https://example.com/jobs/123")
                .setPostedAt(NOW)
                .setRawJson("{\"id\":123}")
                .build();
        RawJob withoutOptionals = RawJob.newBuilder()
                .setExternalId("124")
                .setTitle("Développeur Java")
                .setLocation("Paris")
                .setUrl("https://example.com/jobs/124")
                .build();
        BoardPolled event = BoardPolled.newBuilder()
                .setBoardId("board-1")
                .setCompanyId("company-1")
                .setAdapter("greenhouse")
                .setPolledAt(NOW)
                .setHttpStatus(200)
                .setJobs(List.of(full, withoutOptionals))
                .setFencingToken(42)
                .build();

        BoardPolled copy = roundTrip(event);

        // Avro's own list cannot compare records with a nullable timestamp, so compare the jobs one by one.
        assertThat(copy.getJobs()).containsExactly(full, withoutOptionals);
        copy.setJobs(event.getJobs());
        assertThat(copy).isEqualTo(event);
        assertThat(copy.getPolledAt()).isEqualTo(NOW);
        assertThat(copy.getJobs().get(1).getPostedAt()).isNull();
        assertThat(copy.getJobs().get(1).getRawJson()).isNull();
    }

    @Test
    void fencingTokenDefaultsToZero() {
        BoardPolled event = BoardPolled.newBuilder()
                .setBoardId("board-1")
                .setCompanyId("company-1")
                .setAdapter("lever")
                .setPolledAt(NOW)
                .setHttpStatus(503)
                .setJobs(List.of())
                .build();

        assertThat(event.getFencingToken()).isZero();
    }

    @Test
    void jobEventSurvivesARoundTrip() throws IOException {
        JobEvent event = jobEvent()
                .setNormalizedTitle("java developer")
                .setRemote(true)
                .setPostedAt(NOW)
                .build();

        assertThat(roundTrip(event)).isEqualTo(event);
    }

    @Test
    void jobEventWithoutOptionalFieldsSurvivesARoundTrip() throws IOException {
        JobEvent event = jobEvent().build();

        JobEvent copy = roundTrip(event);

        assertThat(copy).isEqualTo(event);
        assertThat(copy.getNormalizedTitle()).isNull();
        assertThat(copy.getRemote()).isNull();
        assertThat(copy.getPostedAt()).isNull();
    }

    private static JobEvent.Builder jobEvent() {
        return JobEvent.newBuilder()
                .setType(JobEventType.NEW)
                .setFingerprint("abc123")
                .setCompanyId("company-1")
                .setExternalId("123")
                .setTitle("Java Developer")
                .setLocations(List.of("Hyderabad", "Bengaluru"))
                .setUrl("https://example.com/jobs/123")
                .setFirstSeenAt(NOW);
    }

    /** Writes the event to Avro's binary format and reads it back as a new object. */
    private static <T extends SpecificRecordBase> T roundTrip(T event) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        var encoder = EncoderFactory.get().binaryEncoder(bytes, null);
        new SpecificDatumWriter<T>(event.getSchema()).write(event, encoder);
        encoder.flush();

        var decoder = DecoderFactory.get().binaryDecoder(bytes.toByteArray(), null);
        return new SpecificDatumReader<T>(event.getSchema()).read(null, decoder);
    }
}
