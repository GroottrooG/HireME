# 4. Avro with FULL compatibility for all topics

Date: 2026-12-19

## Status

Accepted

## Context

Services exchange events through Kafka, which stores bytes and does not check them. Producers and consumers
are deployed separately, and old events stay in a topic after the code that wrote them has changed. We need a
shared contract, and a rule for changing it without breaking a consumer.

JSON without a schema has no such check, and repeats every field name in every message. Protobuf would also
work, but Avro is the best supported format in the Kafka tooling we use, and the maintainer knows it.

Schema Registry can enforce one of these rules when a schema is registered:

| Mode     | Guarantee                                 | Upgrade first | Add optional field | Add required field | Remove required field |
| -------- | ----------------------------------------- | ------------- | ------------------ | ------------------ | --------------------- |
| BACKWARD | The new schema can read the previous data | Consumers     | Allowed            | Rejected           | **Allowed**           |
| FORWARD  | The previous schema can read new data     | Producers     | Allowed            | Allowed            | Rejected              |
| FULL     | Both                                      | Either        | Allowed            | Rejected           | Rejected              |

"Optional" means the field has a default. The BACKWARD and FULL rows were checked against the local registry
with variations of `JobEvent`; the FORWARD row follows from the definition.

## Decision

- Events are Avro records, defined in `common-schemas/src/main/avro`. Java classes are generated in the build
  and never committed.
- Every subject uses FULL, set explicitly by `./gradlew :common-schemas:registerSchemas`. Subjects follow
  Kafka's default naming, `<topic>-value`.
- Nullable fields are a union with `null` first and a default of `null`.
- The build calls Avro's own compiler from a small task in `build-logic`, because the usual Gradle Avro plugin
  has had no release since 2023.
- KAN-12 first asked for BACKWARD, and also that removing a required field be rejected. BACKWARD allows that
  removal, which would break consumers still on the old schema. FULL rejects it.

## Consequences

- Services can be deployed in any order: old and new schemas can read each other's events.
- Only fields with a default can be added or removed. A required field cannot be dropped or renamed in place;
  that needs a new topic, or a deliberate, temporary change of the subject's mode.
- New fields must therefore be optional, so think twice before making a field required.
- Each version is only checked against the one before it. Replaying a topic that holds events several versions
  old would need FULL_TRANSITIVE for the same guarantee.
- Every service must call `EventSchemas.trust()` at start-up, because Avro only loads classes it is told to
  trust. Forgetting it fails with a `SecurityException` that names the class.
