# 3. Groovy DSL for build scripts

Date: 2026-12-19

## Status

Accepted. Supersedes the Kotlin DSL choice in [ADR 2](0002-gradle-multi-module-build.md); the rest of ADR 2 stands.

## Context

ADR 2 chose the Gradle Kotlin DSL. The one person maintaining this build has experience with Groovy build
files and none with Kotlin ones.

## Decision

All build scripts use the Groovy DSL (`build.gradle`), including the convention plugins in `build-logic/`.

## Consequences

- The maintainer can read and change the build without learning Kotlin first.
- Scripts are less strictly typed, so some mistakes only show up when the build runs and IDE completion is weaker.
