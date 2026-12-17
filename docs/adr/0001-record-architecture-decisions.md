# 1. Record architecture decisions

Date: 2026-12-17

## Status

Accepted

## Context

HireMe will make many decisions that are expensive to reverse: event formats, delivery guarantees, how
boards are polled, where data lives. Six months from now, the code will show *what* was chosen but not
*why*, or which alternatives were rejected. Anyone reading the repo, including future me, needs that
reasoning without digging through chat logs or commit messages.

## Decision

We record every architecturally significant decision as an Architecture Decision Record (ADR), using the
format described by Michael Nygard in
[Documenting Architecture Decisions](https://cognitect.com/blog/2011/11/15/documenting-architecture-decisions).

- ADRs live in `docs/adr/` as Markdown files named `NNNN-short-title.md`, numbered in order.
- Each ADR has a title, date, **Status**, **Context**, **Decision** and **Consequences**.
- Status is one of Proposed, Accepted, Deprecated or Superseded. An accepted ADR is never rewritten. When
  a decision changes, a new ADR supersedes it, and the old one links to its replacement.
- An ADR is committed with the change it describes, in the same pull request.

## Consequences

- The reasoning behind the design stays next to the code and is reviewed like code.
- Writing an ADR forces the alternatives to be named before a choice is made.
- There is a small cost per decision. Only decisions that are hard to reverse, or that a newcomer would
  question, need one; routine choices do not.
