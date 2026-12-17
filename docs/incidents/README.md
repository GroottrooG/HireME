# Incident log

Every incident that affects users or data gets an entry here, even small ones: missed alerts, duplicate
alerts, a board that stopped being polled, a failed deploy. The log is blameless. It records what the
system did and why, so the same failure does not happen twice.

Create one file per incident, named `YYYY-MM-DD-short-title.md`, by copying the template below. Add a
line to the index when you do.

## Index

| Date | Incident | Impact |
| ---- | -------- | ------ |
| none yet | | |

## Template

```markdown
# <Short title>

- **Date:** YYYY-MM-DD
- **Duration:** from first impact (HH:MM IST) to resolution (HH:MM IST)
- **Severity:** SEV1 (users missing alerts or getting wrong ones) / SEV2 (degraded) / SEV3 (no user impact)

## What broke

What users or operators saw, in plain words.

## Impact

Who and what was affected, with numbers: alerts missed, late or duplicated, boards not polled, users affected.

## Timeline

- HH:MM: first sign of the problem
- HH:MM: detected (and how: alert, user report, chance)
- HH:MM: mitigated
- HH:MM: resolved

## Cause

The root cause and the conditions that allowed it. Ask "why" until the answer is something we can change.

## Fix

What was done to stop the impact, and what was changed so it is fixed for good.

## Follow-ups

- [ ] Action, owner, ticket (for example KAN-123)
```
