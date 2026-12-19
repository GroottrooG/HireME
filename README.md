# HireMe

[![CI](https://github.com/GroottrooG/HireME/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/GroottrooG/HireME/actions/workflows/ci.yml)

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
| `test-support`   | Real Kafka, MongoDB, Elasticsearch and Redis containers for tests         |

Design decisions are recorded in [`docs/adr`](docs/adr), and incidents in [`docs/incidents`](docs/incidents).

## Companies covered

[`data/companies.yaml`](data/companies.yaml) lists 50 companies, each with the hiring system (ATS) behind its careers
page. The crawler copies the list into the MongoDB collection `companies` when it starts, so MongoDB must be running.
The counts decide which board adapters to build first. Last checked on 2026-12-19.

| Hiring system    | Companies |
| ---------------- | --------- |
| Greenhouse       | 11        |
| Workday          | 8         |
| Built in-house   | 5         |
| Ashby            | 3         |
| Lever            | 3         |
| SmartRecruiters  | 3         |
| TurboHire        | 3         |
| Unknown          | 3         |
| Kula             | 2         |
| Darwinbox        | 1         |
| Eightfold        | 1         |
| iCIMS            | 1         |
| Keka             | 1         |
| myNextHire       | 1         |
| Oracle           | 1         |
| Radancy          | 1         |
| Recruiterbox     | 1         |
| Zoho Recruit     | 1         |

### Reading job boards

Each hiring system has one `AtsAdapter` in the crawler. Greenhouse and Lever work today; supporting another system
means adding one class and its address in `application.yaml`. Tests use saved responses and never call the real sites.
To try the real ones, run `main` in `AdapterManualCheck` from your IDE.

Set `CRAWLER_CONTACT_EMAIL` in your environment so that job boards can contact you about the crawler. It is sent in
the `User-Agent` header, so use an address you are happy to share, and never commit it.

### Polling schedule

At start-up the crawler also creates one document per company in the MongoDB collection `boards`. Every 30 seconds it
polls the boards whose `nextPollAt` has passed, then sets `nextPollAt` to 10 minutes later. The schedule is in MongoDB,
so it survives a restart. A board whose hiring system has no adapter yet is stored but not polled.

**Known limitation:** run only one crawler. Two would poll every board twice, because nothing reserves a board.

### Poll events

Each successful poll is published to the Kafka topic `board.polled` as a `BoardPolled` event with every job on the
board. The key is the board id, so all events of one board are on one partition and are read in order. So the crawler
needs Kafka and Schema Registry, with the [schemas registered](#3-register-the-event-schemas).

- **A failed poll is not published.** It has no jobs, which a consumer could mistake for a company that closed them all.
- **If an event cannot be published,** the error is logged and the board is marked `FAILING`. The next poll, 10 minutes
  later, has the full list of jobs again.
- **Events can be large:** the biggest board is 8 MB, or almost 1 MB compressed. The producer compresses events and
  allows 20 MB before compression, and the topic allows 5 MB after it.

## Running locally

### Requirements

- **JDK 21.** Gradle itself needs JDK 17 or newer, so point `JAVA_HOME` at a modern JDK.
- **Docker** with Compose v2 (Docker Desktop on Windows and macOS). Give it at least 4 GB of memory; the
  stack uses about 2.5 GB.
- **make** is optional. On Windows, `infra/stack.ps1` runs the same commands.

### 1. Start the local stack

Kafka, Schema Registry, MongoDB, Elasticsearch, Redis and a Kafka UI, all defined in
[`infra/docker-compose.yml`](infra/docker-compose.yml). Run these from the repo root:

| What                                  | make                  | Windows PowerShell                | Plain Docker Compose                                          |
| ------------------------------------- | --------------------- | --------------------------------- | ------------------------------------------------------------- |
| Start, wait until healthy             | `make up`             | `.\infra\stack.ps1 up`            | `docker compose -f infra/docker-compose.yml up -d --wait`     |
| Start with Kibana too                 | `make up KIBANA=1`    | `.\infra\stack.ps1 up -Kibana`    | add `--profile kibana` before `up`                            |
| Stop, keep the data                   | `make down`           | `.\infra\stack.ps1 down`          | `docker compose -f infra/docker-compose.yml down`             |
| Stop and **delete all data**          | `make reset`          | `.\infra\stack.ps1 reset`         | `docker compose -f infra/docker-compose.yml down -v`          |
| Follow logs (all, or one service)     | `make logs S=kafka`   | `.\infra\stack.ps1 logs kafka`    | `docker compose -f infra/docker-compose.yml logs -f kafka`    |

`up` returns once every health check passes (about 25 seconds after the first image download) and fails
after 2 minutes if one does not. On start-up a one-off `kafka-init` container creates the topics
`board.polled`, `jobs.new`, `jobs.updated` and `jobs.closed` (3 partitions each). Automatic topic creation is
off, so a misspelled topic name fails loudly. Data lives in named volumes and survives `down`; only `reset`
deletes it.

### 2. Build and run the services

```bash
./gradlew build                # compile, check formatting and test every module
./gradlew :crawler:bootRun     # start one service (also differ, matcher, notifier, api, hiring-index)
./gradlew spotlessApply        # fix formatting
```

`build` also runs the integration tests, which start their own throwaway containers with Testcontainers. Docker must
be running, but the local stack does not need to be. To give a Spring Boot test a real dependency, import what it
needs, for example `@Import(KafkaTestContainer.class)`. Image versions there should match the local stack.

GitHub Actions runs the same `./gradlew build` on every pull request and every push to `main`.

### 3. Register the event schemas

```bash
./gradlew :common-schemas:registerSchemas    # needs the local stack running
```

Events are Avro records in [`common-schemas/src/main/avro`](common-schemas/src/main/avro), and `build` generates
their Java classes. This command registers them in Schema Registry with `FULL` compatibility, and fails if a
change is incompatible. Run it again after changing a schema or after `reset`. See
[ADR 4](docs/adr/0004-avro-with-full-compatibility.md) for what may change safely.

### Ports and UIs

Services you run on your machine (`bootRun`, tests) use the **host** address. Containers on the stack's
network use the **container** address.

| Service         | Host address                                   | Container address            | Notes                                       |
| --------------- | ---------------------------------------------- | ---------------------------- | ------------------------------------------- |
| Kafka           | `localhost:9092`                               | `kafka:29092`                | KRaft mode, one broker, no ZooKeeper        |
| Schema Registry | [http://localhost:8081](http://localhost:8081) | `http://schema-registry:8081` | Avro schemas, e.g. `/subjects`              |
| MongoDB         | `mongodb://localhost:27017`                    | `mongodb://mongodb:27017`    | No authentication                           |
| Elasticsearch   | [http://localhost:9200](http://localhost:9200) | `http://elasticsearch:9200`  | Single node, security off, 1 GB heap        |
| Redis           | `localhost:6379`                               | `redis:6379`                 | Append-only file on                         |
| **Kafka UI**    | [http://localhost:8089](http://localhost:8089) |                              | Topics, messages, consumer groups, schemas  |
| **Kibana**      | [http://localhost:5601](http://localhost:5601) |                              | Only when started with Kibana               |

Port 8080 is left free for the `api` service.

> **Local use only.** Nothing in this stack has a password, and Elasticsearch runs with security disabled. Never
> reuse these settings in anything reachable from the internet.

### Quick checks

```bash
curl localhost:9200                                                      # Elasticsearch: cluster info
docker compose -f infra/docker-compose.yml exec redis redis-cli ping     # Redis: PONG
docker compose -f infra/docker-compose.yml exec mongodb mongosh --quiet --eval "db.adminCommand('ping')"

# Kafka: type a message, press Enter, then Ctrl+C
docker compose -f infra/docker-compose.yml exec kafka kafka-console-producer --bootstrap-server localhost:9092 --topic board.polled
docker compose -f infra/docker-compose.yml exec kafka kafka-console-consumer --bootstrap-server localhost:9092 --topic board.polled --from-beginning
```

## Project layout

```
build-logic/              convention plugins shared by all modules
data/companies.yaml       companies to poll and the hiring system each one uses
gradle/libs.versions.toml one place for every dependency version
<module>/                 one Gradle module per service
infra/                    local stack: docker-compose.yml and stack.ps1
Makefile                  up, down, reset and logs for the local stack
docs/adr/                 architecture decision records
docs/incidents/           incident log and template
```
