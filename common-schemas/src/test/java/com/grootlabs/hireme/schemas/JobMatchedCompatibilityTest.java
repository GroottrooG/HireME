package com.grootlabs.hireme.schemas;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import org.apache.avro.Schema;
import org.apache.avro.SchemaCompatibility;
import org.apache.avro.SchemaCompatibility.SchemaCompatibilityType;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericDatumWriter;
import org.apache.avro.generic.GenericRecord;
import org.apache.avro.io.DecoderFactory;
import org.apache.avro.io.EncoderFactory;
import org.apache.avro.specific.SpecificDatumReader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Matches from before users had their own id can still be waiting in Kafka, so the new schema must read them. */
class JobMatchedCompatibilityTest {

    private static final Instant NOW = Instant.parse("2026-12-19T10:15:30.123Z");

    @BeforeAll
    static void trustEventClasses() {
        EventSchemas.trust();
    }

    @Test
    void theOldAndTheNewSchemaCanReadEachOther() throws IOException {
        // Both ways, which is what FULL means in Schema Registry.
        assertThat(canRead(JobMatched.getClassSchema(), firstVersion())).isTrue();
        assertThat(canRead(firstVersion(), JobMatched.getClassSchema())).isTrue();
    }

    @Test
    void anOldEventKeepsItsChatIdAndHasNoUserId() throws IOException {
        GenericRecord old = new GenericData.Record(firstVersion());
        old.put("chatId", 555L);
        old.put("fingerprint", "print-1");
        old.put("companyId", "groww.in");
        old.put("title", "Java Developer");
        old.put("locations", List.of("Pune"));
        old.put("url", "https://example.com/jobs/1");
        old.put("firstSeenAt", NOW.toEpochMilli());

        var bytes = new ByteArrayOutputStream();
        var encoder = EncoderFactory.get().binaryEncoder(bytes, null);
        new GenericDatumWriter<GenericRecord>(old.getSchema()).write(old, encoder);
        encoder.flush();
        var decoder = DecoderFactory.get().binaryDecoder(bytes.toByteArray(), null);
        JobMatched read =
                new SpecificDatumReader<JobMatched>(old.getSchema(), JobMatched.getClassSchema()).read(null, decoder);

        assertThat(read.getChatId()).isEqualTo(555);
        assertThat(read.getUserId()).isNull();
        assertThat(read.getTitle()).isEqualTo("Java Developer");
    }

    @Test
    void aNewEventNeedsNoChatId() {
        JobMatched match = JobMatched.newBuilder()
                .setUserId("user-1")
                .setFingerprint("print-1")
                .setCompanyId("groww.in")
                .setTitle("Java Developer")
                .setLocations(List.of("Pune"))
                .setUrl("https://example.com/jobs/1")
                .setFirstSeenAt(NOW)
                .build();

        assertThat(match.getChatId()).isZero();
        assertThat(match.getUserId()).isEqualTo("user-1");
    }

    private static boolean canRead(Schema reader, Schema writer) {
        return SchemaCompatibility.checkReaderWriterCompatibility(reader, writer)
                        .getType()
                == SchemaCompatibilityType.COMPATIBLE;
    }

    private static Schema firstVersion() throws IOException {
        try (InputStream in = JobMatchedCompatibilityTest.class.getResourceAsStream("/JobMatched-v1.avsc")) {
            return new Schema.Parser().parse(in);
        }
    }
}
