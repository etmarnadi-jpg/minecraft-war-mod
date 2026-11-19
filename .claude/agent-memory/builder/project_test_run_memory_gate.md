---
name: test-run-memory-gate
description: When the selftest game may start on the Mac (manager's gate, changed 13 Oct 2026): Ethan's game closed, memory_pressure free >= 30%, pressure level 1 OR 2 (4 = wait); swap-used is NOT a gate
metadata:
  type: project
---
Start `selftest/run-bg.sh` only when all three hold:
(a) Ethan's game is not running: `pgrep -f "[F]abricMcEmu.*Application Support/minecraft"` prints nothing (the brackets stop a waiting until-loop from matching its own command line: without them it never ends). That pattern also matches his "Java Play" copy (gameDir ~/builds/minecraft-play; its Java lives under Application Support). Ethan's rule of 13 Oct: the Java Play game may be closed for testing (`war/play-guard.sh` does it when memory is short), so the real-folder check is `pgrep -f "[g]ameDir $HOME/Library/Application Support/minecraft"`; say so in the report;
(b) `memory_pressure | tail -1` shows free at least 30%;
(c) `sysctl -n kern.memorystatus_vm_pressure_level` is 1 or 2 (warn is acceptable since 13 Oct 2026); 4 (critical) = wait.

**Why:** on 12-13 Oct the level sat at 2 all night (Chrome, Claude.app and a com.apple.Virtualization helper holding ~10 GB), so the old "level 1 only" gate blocked phase 4 for 3 hours. The manager widened it on 13 Oct 02:15. Swap-used was withdrawn as a gate on 12 Oct (macOS keeps it high).

**How to apply:** check right before each run, in its own command; at warn the tests that time a client-held key or count client ticks can flake, so write tests in server game time (see MAP.md selftest notes).

A full run can still be stopped by mac-heavy (swap growth, 13 Oct run 3 after 23 min); the checks it did not reach can be covered by the quick `BCTEST_ONLY=` run instead of a 4th full run.

Related: [[ethan-plays-while-building]]
