---
name: walk-test-traps
description: Traps met building walking-inside-a-vehicle tests (big tank 8C): floor markers block walking, payload-before-spawn race, async screenshots, unloaded heightmaps
metadata:
  type: project
---

Traps found in phase 8C (big tank walk-in, 14 Oct 2026) that cost quick runs:

- A marker block placed ON the floor stops a walking test player (he never moves, the check reads "never got in"). Set markers flush into the floor.
- The server's "you are inside tank N" message can reach the client before the client knows entity N (just spawned). Keep it and retry for about 2 s.
- `Screenshot.takeScreenshot` hands the pixels back a few frames later; a check that compares captures must wait for `JetViewTests.got[slot]`, not a fixed 4 ticks (the roof comparison read null = -100%).
- The heightmap of an unloaded chunk reads the bottom of the world: load the chunks with `getChunk` first.
- An autopilot drive of a test vehicle can leave the parent vehicle somewhere bad (small tanks fell into the void); make a fresh parent at a known spot at the start of each stage.
- `./build.sh` does not rebuild `selftest/bctest.jar`: after editing a check, run `selftest/build.sh` or the quick run tests the old check and its pass means nothing (cost 2 quick runs on 14 Oct).
- Full runs lag: a check read on the client at a fixed tick (t==34) can see the server 0-1 ticks on; judge server facts on the server thread by game time.

**Why:** each one looked like a game bug and was a test bug.
**How to apply:** check these first when a walking/docking/picture check fails oddly. See [[selftest-arena-traps]] and [[selftest-picture-timing]].
