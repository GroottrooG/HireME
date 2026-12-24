# 5. Leases with fencing tokens in MongoDB instead of Redis locks

Date: 2026-12-25

## Status

Accepted

## Context

Several crawlers should be able to run at once, with each due board polled by only one of them. So a crawler must
reserve a board before polling it.

- If a reservation never ends, a crawler that crashes keeps its board for ever. So it needs an end time: a lease.
- A lease alone is not safe. A crawler can pause (garbage collection, a slow network, a suspended VM) until its lease
  has ended and another crawler has the board. It does not notice, wakes up, and publishes an old list of jobs. The
  differ would then close jobs that are open, and announce them again at the next poll.
- Checking the lease just before publishing does not help: the pause can come right after the check.

Martin Kleppmann's "How to do distributed locking" describes this, and the answer: a number that goes up with every
lease (a fencing token), checked by whoever receives the result.

| Option | For | Against |
| --- | --- | --- |
| Redis lock (`SET NX PX`, Redlock) | Fast; well known | One more service in production; gives no fencing token by itself; the lock and the board's schedule are in two places, which can disagree |
| Kafka: one partition of boards per crawler | No locks | Rebalances also hand work over while the old owner may still be running; needs a separate scheduler |
| **Lease on the board's own MongoDB document** | Claim, schedule and token change together in one atomic update; nothing new to run | Slower than Redis; idle crawlers have to ask for work |

## Decision

- A lease is three fields on the document in `boards`: `leaseOwner`, `leaseUntil` and `fencingToken`.
- **Claim:** one `findAndModify` that finds a due board without a valid lease, sets the lease and adds 1 to the token.
  MongoDB changes a single document atomically, so two crawlers cannot both succeed.
- **One board at a time.** Boards claimed in bulk would use up their leases while they wait for their turn.
- **Release:** sets the next poll and clears the lease, only if the token is still ours.
- **Fence:** the token travels in `BoardPolled`. The differ stores the highest one per board in `fences`, and ignores a
  poll with a lower one. An equal token is accepted, because Kafka can deliver an event twice.
- A lease lasts 60 seconds. One board takes at most about 50: 10 to download and 40 to publish.

## Consequences

- A lease prevents double work in the normal case; the token keeps the data right when the lease fails. After a long
  pause a board can still be **polled** twice, but the late result is not **used**.
- If a crawler dies, its board waits up to 60 seconds for another one.
- `leaseUntil` uses each crawler's own clock. A wrong clock can end a lease early, which costs a double poll. It cannot
  cause wrong data, because the token does not depend on time.
- Tokens must never go down. Deleting a board, or restoring `boards` without `fences`, starts its tokens again below
  the stored one, and the differ would ignore the board until they catch up. Delete the board's fence as well.
- Every new consumer of `board.polled` that stores state needs the same check.
- Claiming costs one MongoDB write per board and poll. That is nothing at hundreds of boards; it is the first thing to
  measure at many thousands.
- Crawler and differ can be upgraded in either order. Going **back** is different: a crawler from before this change
  sends token 0, which the differ now ignores for every board it has a fence for. Roll back the differ too, or delete
  the `fences` collection.
