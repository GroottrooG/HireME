# HireMe

[![CI](https://github.com/GroottrooG/HireME/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/GroottrooG/HireME/actions/workflows/ci.yml)

**Job alerts within minutes of a company posting a role, matched to your resume.**

Job boards and aggregators show new roles hours or days late, and their alerts match keywords, not experience.
HireMe polls the careers pages of hundreds of companies directly through their hiring systems (Greenhouse,
Lever, Workday, Keka, Darwinbox and others), spots new postings within minutes, and sends each one on
Telegram only to people whose skills and experience fit it. Every alert is delivered exactly once, and how
long each alert takes to arrive is measured and published.

## Architecture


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
| `matcher`        | Matches new jobs against user subscriptions; resumes come later            |
| `notifier`       | Runs the Telegram bot where users sign up, and sends the alerts            |
| `api`            | Public API for sign-up, subscriptions and the web app                      |
| `hiring-index`   | Computes hiring trends by company and role over daily and weekly windows   |
| `test-support`   | Real Kafka, MongoDB, Elasticsearch and Redis containers for tests         |
| `e2e-tests`      | Runs the four services together, from a job board to a Telegram alert      |

Design decisions are recorded in [`docs/adr`](docs/adr), and incidents in [`docs/incidents`](docs/incidents).

## Companies covered

[`data/companies.yaml`](data/companies.yaml) lists 233 companies, each with the hiring system (ATS) behind its careers
page. The crawler copies the list into the MongoDB collection `companies` when it starts, so MongoDB must be running.
The counts decide which board adapters to build first. Last checked on 2026-12-21.

| Hiring system    | Companies |
| ---------------- | --------- |
| Greenhouse       | 63        |
| Unknown          | 46        |
| Workday          | 32        |
| Lever            | 25        |
| Ashby            | 20        |
| Kula             | 13        |
| Built in-house   | 10        |
| SmartRecruiters  | 6         |
| Oracle           | 3         |
| TurboHire        | 3         |
| Darwinbox        | 2         |
| Eightfold        | 2         |
| Radancy          | 2         |
| iCIMS            | 1         |
| Keka             | 1         |
| myNextHire       | 1         |
| Recruitee        | 1         |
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

**Several crawlers can run at once.** Each claims one board at a time with a 60-second lease, stored on the board in
MongoDB. If a crawler pauses past its lease and another takes over, its late result carries a lower fencing token, and
the differ ignores it. See [ADR 5](docs/adr/0005-leases-with-fencing-tokens-in-mongodb.md).

### Poll events

Each successful poll is published to the Kafka topic `board.polled` as a `BoardPolled` event with every job on the
board. The key is the board id, so all events of one board are on one partition and are read in order. So the crawler
needs Kafka and Schema Registry, with the [schemas registered](#3-register-the-event-schemas).

- **A failed poll is not published.** It has no jobs, which a consumer could mistake for a company that closed them all.
- **If an event cannot be published,** the error is logged and the board is marked `FAILING`. The next poll, 10 minutes
  later, has the full list of jobs again.
- **Events can be large:** the biggest board is 8 MB, or almost 1 MB compressed. The producer compresses events and
  allows 20 MB before compression, and the topic allows 5 MB after it.

## The Telegram bot

The `notifier` runs a Telegram bot where users sign up and choose which jobs they want. It stores what they choose in
MongoDB, and sends them an alert for each new job that fits.

| Command                         | What it does                                                         |
| ------------------------------- | -------------------------------------------------------------------- |
| `/start`                        | Signs up, or turns alerts back on. Filters are kept                  |
| `/keywords java, spring boot`   | Words to look for in the job title                                   |
| `/locations bangalore, remote`  | Where the user wants to work                                         |
| `/companies`                    | Lists the companies; `/companies groww, cred` chooses some           |
| `/settings`                     | Shows the current filters                                            |
| `/stop`                         | Turns alerts off, and keeps the filters                              |

Telegram allows at most 4,096 characters in one message, so a longer reply, such as the full `/companies` list, is
sent as several messages, cut between lines.

Values are split on commas, trimmed and lower-cased. Repeats and empty values are dropped. A filter takes at most 20
values of at most 40 characters, and `any` on its own removes the filter. Anything else gets the help message.

Users are stored in the MongoDB collection `users`, with a random id of their own and the channels that reach them (for
now only Telegram, see [ADR 6](docs/adr/0006-users-with-their-own-id-and-a-list-of-channels.md)). Their filters are in
`subscriptions`, under the same id. Companies are stored by domain, such as `groww.in`, and are read from `companies`,
which the crawler fills. So the crawler must have run once before `/companies` can list anything.

### The bot token

The token from [BotFather](https://t.me/BotFather) controls the bot, so it is a secret. It is read from the
environment variable `TELEGRAM_BOT_TOKEN` and is never in the repository, not even as a default.

```powershell
$env:TELEGRAM_BOT_TOKEN = "123456789:AA..."     # PowerShell, for this window only
.\gradlew.bat :notifier:bootRun
```

In IntelliJ, put it in the run configuration: **Run → Edit Configurations → NotifierApplication → Environment
variables**. If you set it for your Windows user with `setx`, restart IntelliJ, which only reads the environment when
it starts. Never save a run configuration that holds the token as a project file.

**If the variable is missing, the notifier refuses to start**, with this message:

```
notifier.telegram.bot-token is not a bot token. Is TELEGRAM_BOT_TOKEN set where the application runs?
```

This is on purpose. Spring does not fail when `${TELEGRAM_BOT_TOKEN}` has no value: it keeps that text as it is, and
the bot would only fail later at its first call. So `TelegramProperties` checks that the token looks like
`<digits>:<letters, digits, _ or ->` and stops the start-up if it does not. The same check catches a token pasted with
a space or a line break. Then, at start-up, the notifier calls Telegram's `getMe`, so a token that looks right but is
wrong also stops the start, and a good one is logged as `Connected to Telegram as @<bot username>`. The token itself
never appears in logs or error messages.

### How the bot gets messages: long polling

The notifier has no web server, and Telegram does not call it. Instead, one thread named `telegram-poller` asks
Telegram for new messages with `getUpdates` in a loop:

1. It sends `getUpdates` with an `offset` and a `timeout` of 30 seconds.
2. Telegram holds the request open until a message arrives, or until 30 seconds pass with nothing new. Then it
   answers, with the messages or an empty list. This is **long polling**: one open request at a time, not a request
   every second.
3. The notifier answers each message with `sendMessage`, then sets `offset` to the last update id plus one.
4. Asking from the new `offset` tells Telegram it can forget the earlier messages. Then the loop starts again.

So a quiet log is normal. The bot logs nothing while it waits, and only sign-ups, `/start` and `/stop` are logged.
Message text is never logged, because it is the user's.

- **A restart loses nothing.** The `offset` is only kept in memory, but Telegram keeps messages that were not
  confirmed for up to 24 hours. Messages sent while the notifier was down are answered when it starts again.
- **If Telegram or the network is down,** the poller logs one warning, waits 5 seconds and tries again.
- **One message that fails** (for example, because MongoDB is down) is logged and skipped. The others are still
  answered.
- **Run only one notifier per token.** Telegram allows one `getUpdates` caller at a time and refuses the second with
  `409 Conflict`. Webhooks, where Telegram calls us instead, can come later, when the notifier runs on a server with
  an HTTPS address.

Tests never call the real Telegram. `src/test/resources/config/application.yaml` sets a fake token and turns polling
off (`notifier.polling.enabled: false`), and `TelegramClientTest` uses WireMock in place of Telegram.

### Trying it by hand

1. Start the local stack, then the notifier with `TELEGRAM_BOT_TOKEN` set. Wait for `Connected to Telegram as @...`.
2. In Telegram, open that bot and send `/start`, then `/keywords java, spring boot`, `/companies`, `/settings`,
   `/stop` and `/start` again. Each command gets a reply that shows the filters.
3. Check MongoDB:
   `docker compose -f infra/docker-compose.yml exec mongodb mongosh hireme --quiet --eval "db.subscriptions.find()"`

To get alerts, also [register the schemas](#3-register-the-event-schemas), then start the matcher, the differ and last
the crawler. The matcher's very first start reads only jobs that arrive from then on, so it must run before the differ.

## Matching and alerts

The `matcher` reads each new job from `jobs.new` and compares it with every active subscription. For each user it fits,
it publishes a `JobMatched` event to the topic `matches`. The `notifier` reads those and sends the alert:

> **Groww**<br>
> Java Developer<br>
> Bangalore<br>
> Posted 5 min ago<br>
> `[ Apply ]`

**A job fits when all three filters fit.** Within one filter, one value is enough, and an empty filter fits everything.

- **Keywords** are looked for in the title, and **locations** in the job's locations, as whole words and ignoring case.
  So `java` fits "Senior Java Developer" but not "JavaScript Developer", and `c++` and `.net` work too. A job with no
  location does not fit a location filter.
- **Companies** are compared by domain.

**Old jobs are skipped.** "New" on `jobs.new` only means new to us: the first poll of a board reports every job on it,
and a job that closed and came back is reported again. So a job gets no alert if we first saw it more than 24 hours
ago, or if its company posted it more than 7 days ago.

**The matcher keeps subscriptions in memory** and reads them again every 30 seconds
(`matcher.subscriptions-refresh`), so a changed filter or `/stop` can take that long to have an effect.

### Time to alert

Each alert is stored in the MongoDB collection `alerts` with `sentAt` and `latencyMs`: the time from when we first saw
the job until Telegram accepted the alert. The time before that, until the next poll of the board, is not in it. The
timer `alert.latency` keeps the last hour, and the notifier logs its p50 and p95 once an hour if there were alerts.

### Known limitations

- **A board's first poll alerts for every job on it from the last 7 days** (KAN-57). A first start with an empty
  database polls every board for the first time, so set a narrow filter before starting the crawler.
- **An alert can be sent twice** if the notifier crashes after sending it and before storing it. Otherwise a repeated
  event is recognised by user and job, and skipped.
- **An alert that fails 5 times, a second apart, is logged and dropped,** for example when a user blocked the bot. The
  others on the same partition wait during those tries.
- **No synonyms:** `bangalore` does not find a job in "Bengaluru".
- **Lever gives the date a posting was created,** not published, so a job drafted more than 7 days earlier is skipped.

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
`board.polled`, `jobs.new`, `jobs.updated`, `jobs.closed` and `matches` (3 partitions each). Automatic topic creation
is off, so a misspelled topic name fails loudly. Run `up` again after pulling a change that adds a topic. Data lives in
named volumes and survives `down`; only `reset` deletes it.

### 2. Build and run the services

```bash
./gradlew build                # compile, check formatting and test every module
./gradlew :crawler:bootRun     # start one service (also differ, matcher, notifier, api, hiring-index)
./gradlew spotlessApply        # fix formatting
```

`build` also runs the integration tests, which start their own throwaway containers with Testcontainers. Docker must
be running, but the local stack does not need to be. To give a Spring Boot test a real dependency, import what it
needs, for example `@Import(KafkaTestContainer.class)`. Image versions there should match the local stack.

GitHub Actions runs the same `./gradlew build` on every push to any branch, so a branch is checked before it has a
pull request, and the pull request shows that run. A newer push to the same branch cancels the older run, except on
`main`. To run it again by hand, use **Run workflow** on the CI page under Actions.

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
e2e-tests/                the services together, against a fake job board and a fake Telegram
infra/                    local stack: docker-compose.yml and stack.ps1
Makefile                  up, down, reset and logs for the local stack
docs/adr/                 architecture decision records
docs/incidents/           incident log and template
```
