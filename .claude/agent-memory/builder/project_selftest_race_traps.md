---
name: selftest-race-traps
description: Selftest checks that fail only under load because client ticks and server ticks drift apart; how phase 11B fixed T-M4b, T-J6, check 2, T-M4a, T-JV1
metadata:
  type: project
---

Under a loaded Mac the client runs several ticks per frame and the server batches packets, so "N client ticks later"
is not "N server ticks later". Seen in the phase 11 full run (14 Oct 2026):
- T-M4b benches all read x 2.50 = the spawn spot: two server.execute calls 4 client ticks apart ran in one server tick.
- T-J6: a 4-tick Shift tap arrived as press+release in one server tick, so no eject.
- check 2: the F hit landed after the 6-tick window (zombie at 18 HP when check 5 began).
- T-M4a: barrel angle identical 4 ticks apart (no new frame drawn / firing state synced late).
- T-JV1: world changes (war smoke) between frames counted as jet pixels.

**Why:** these looked like regressions but were races; weakening thresholds would hide real bugs.

**How to apply:** wait on server game time (`server.overworld().getGameTime()`) or on the server-side state itself,
hold keys until the server confirms, compare frames in with/without/with/without order. Related: [[selftest-picture-timing]].
