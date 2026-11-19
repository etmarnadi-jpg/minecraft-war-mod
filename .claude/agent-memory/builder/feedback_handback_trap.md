---
name: builder-handback-trap
description: A builder must never end its turn idle while a test runs; wait with a foreground Bash loop, and remove the old latest.log first
metadata:
  type: feedback
---

Never end a turn while waiting for a test run: ending the turn hands back to the manager early ("[handback-send-enforce]"),
and the manager then has to send the builder back. Wait with a foreground Bash loop of up to 600000 ms, e.g.
`for i in $(seq 1 58); do grep -q "DONE" testrun/logs/latest.log && break; sleep 10; done` (a bare `sleep 30` is blocked).

**Why:** phase 11C (14 Oct) was handed back twice mid-run this way; and once an old latest.log still held "FAIR RESULT",
so the wait loop ended at once and read the previous run's result.

**How to apply:** before starting a run you will wait on, `rm -f testrun/logs/latest.log`; then loop on the new log.
Never rebuild a jar while a run sits in mac-heavy's 30 s cooldown (run.sh copies the jars only after it, at the
"jar under test" line). Related: [[war-fairness-runs]], [[selftest-picture-timing]].
