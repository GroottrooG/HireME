# 6. Users with their own id and a list of channels

Date: 2026-12-28

## Status

Accepted

## Context

The Telegram chat id was also the user id: in `users`, `subscriptions`, `alerts`, the `matches` topic and the matcher.
Somebody who only wants email, or only uses the website, could not exist. Email (KAN-64) and the website (KAN-41) both
need such users.

## Decision

- **A user has a random id of our own** (a UUID), and a list of channels: type, address, verified, enabled. The id says
  nothing about how to reach the user.
- **The matcher knows users, never channels.** It publishes "this job fits user X", keyed by the user id.
- **The notifier turns a user into channels.** For each channel that is enabled and verified, it calls the
  `ChannelSender` with that type. Spring collects the senders, so a new channel is one new class.
- **The channel type is text, not an enum.** With an enum, each new channel would also change a shared class.
- **One alert record per user, job and channel.** If the email fails after Telegram worked, the retry sends only the
  email.
- **A unique index on type and address** stops two users from having the same channel. Checking in the code first would
  not be enough: two sign-ups can both check, both find nothing, and both insert. The index is partial, so documents
  without channels do not count as duplicates of each other.
- **`JobMatched` changes in steps** (expand and contract), because ADR 4 forbids removing a required field:
  1. now: add the optional `userId`, and give `chatId` a default. New events have no chat id;
  2. later, when no old event is left in Kafka: remove `chatId`, which is allowed once it has a default.

## Alternatives

- **Keep the chat id, and invent ids for the others.** Less work today, but every service would have to know which kind
  of id it has.
- **A separate `channels` collection.** Useful with many channels per user. With a handful, a list in the user document
  is one read, and is changed in one atomic step.
- **Migrate the old users.** Written off: there were two, both testers. They send `/start` again.

## Consequences

- Old users, subscriptions and alerts are deleted at the deploy (see `docs/deploy.md`). Jobs and boards are not touched.
- The notifier must be deployed before or together with the matcher. An old notifier would read a new event as chat 0.
- A match written before the change has no user id and is skipped: its user is deleted at the deploy.
- Every bot command costs one more read, to find the user of a chat. It uses the unique index. Because that index is
  partial, the query must name `channels.address` outside `$elemMatch`, or MongoDB reads every user; a test checks it.
- A user has at most one channel of each type, because sent alerts are remembered per type.
- A failing channel makes Kafka hand over the whole match again, up to 5 times. The other channels are not sent twice,
  but the user's next alerts wait. A crash between sending and saving can still send twice, until KAN-28.
- The old version cannot read the new user records. Going back means deleting them first (see `docs/deploy.md`).
