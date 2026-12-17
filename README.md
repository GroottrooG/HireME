# HireMe

**Job alerts within minutes of a company posting a role, matched to your resume.**

Job boards and aggregators show new roles hours or days late, and their alerts match keywords, not experience.
HireMe polls the careers pages of hundreds of companies directly through their hiring systems (Greenhouse,
Lever, Workday, Keka, Darwinbox and others), spots new postings within minutes, and sends each one on
Telegram only to people whose skills and experience fit it. Every alert is delivered exactly once, and how
long each alert takes to arrive is measured and published.

## Architecture

> Placeholder: a diagram and walkthrough will land with the first end-to-end flow (Phase 1).

Services talk through Kafka events with Avro schemas:

```
crawler ──board.polled──▶ differ ──job events──▶ matcher ──matches──▶ notifier ──▶ Telegram
                                     │
                                     └──────────▶ hiring-index (Kafka Streams)
api: sign-up, subscriptions, resume upload and the web app
```

| Module           | Role                                                                       |
| ---------------- | -------------------------------------------------------------------------- |
| `common-schemas` | Event schemas shared by every service                                      |
| `crawler`        | Polls company job boards on a schedule and publishes what it found         |
| `differ`         | Compares each poll with the last one and emits new and closed jobs         |
| `matcher`        | Matches new jobs against user subscriptions and resumes                    |
| `notifier`       | Delivers alerts, exactly once                                              |
| `api`            | Public API for sign-up, subscriptions and the web app                      |
| `hiring-index`   | Computes hiring trends by company and role over daily and weekly windows   |

Design decisions are recorded in [`docs/adr`](docs/adr), and incidents in [`docs/incidents`](docs/incidents).

## Running locally

Requirements: JDK 21. Gradle itself needs JDK 17 or newer, so point `JAVA_HOME` at a modern JDK.

```bash
./gradlew build                # compile, check formatting and test every module
./gradlew :crawler:bootRun     # start one service (also differ, matcher, notifier, api, hiring-index)
./gradlew spotlessApply        # fix formatting
```

The local stack (Kafka, Schema Registry, MongoDB, Elasticsearch, Redis) arrives with Docker Compose in a later
step.

## Project layout

```
build-logic/              convention plugins shared by all modules
gradle/libs.versions.toml one place for every dependency version
<module>/                 one Gradle module per service
docs/adr/                 architecture decision records
docs/incidents/           incident log and template
```
