# 2. One Gradle build with a module per service

Date: 2026-12-17

## Status

Accepted. The choice of the Kotlin DSL is superseded by [ADR 3](0003-groovy-dsl-for-build-scripts.md).

## Context

HireMe is a set of services connected by Kafka: crawler, differ, matcher, notifier, api and hiring-index,
plus shared event schemas. They must agree on library versions and event formats, and one person develops
all of them. Separate repositories would mean versioning and publishing the schemas, and keeping build
setup in sync by hand across seven builds.

## Decision

- A single repository and a single Gradle build, with one module per service plus `common-schemas`.
- Gradle Kotlin DSL for all build scripts.
- One version catalog, `gradle/libs.versions.toml`, for every library and plugin version. Versions that
  Spring Boot manages come from its BOM (as a Gradle `platform`), so the catalog names them without a
  version.
- Shared build logic lives in convention plugins in the included build `build-logic/`:
  `hireme.java-conventions`, `hireme.java-library` and `hireme.spring-boot-service`. Module build files
  only choose a convention and list their own dependencies. We do not use `allprojects`/`subprojects`
  blocks.
- Formatting is enforced with Spotless (palantir-java-format), and `spotlessCheck` runs as part of `build`.

## Consequences

- A schema change and every consumer it affects are built and tested in one commit.
- Services still deploy independently: each module produces its own boot jar and, later, its own image.
- Upgrading a library is a one-line change in the catalog.
- Every service builds on every change. If build time becomes a problem, Gradle's build cache and
  `--parallel` are the first fixes; splitting the repo is the last.
