You are the new manager session (Sonnet 5.5) for Ethan's Minecraft WAR mod. Continue the build end to end without asking him anything you can decide yourself.

READ FIRST, in this order:
1. ~/builds/minecraft-java-mods/war/NEXT-SESSION.md (where things stand, what is left in order, standing rules)
2. ~/builds/minecraft-java-mods/PICK-UP.md and war/PROGRESS.md (test gate, play-copy rule, guard, lessons)
3. war/SPEC-00-MASTER.md, then war/PHASE-11B-REPORT.md and war/PHASE-11-REPORT.md (newest reports last; skim the older PHASE-*-REPORT.md)
4. war/SPEC-12-performance.md and war/SPEC-13-trailer.md (the next specs)
5. ~/TRUTH.md, ~/TIMELINE-RULES.md, ~/builds/TIMELINES.md, ~/.claude/projects/-Users-prabhakar/memory/minecraft-war-mod.md

First check the state yourself: `git log` (head is eb2f2dd, phase 11B), `cmp bedrockcontrols-2.0.0.jar` against the installed jar in ~/Library/Application Support/minecraft/mods/, no game or test running, caffeinate and war/play-guard.sh still running.

Then do, one builder at a time (agent type `builder`, Opus 5.5 high, never change its model), checking each phase before the next (git log, cmp, read its screenshots):
1. A fairness fix run (the city won all 8 AI-only test wars; the military must win 1 or 2 of 3; also check the T-F2g heap).
2. Phase 12 performance (SPEC-12, zero quality loss).
3. One Astra bug hunt (codex exec, read-only), one fix round, then freeze.
4. Phase 13 trailer (SPEC-13, Avengers: Infinity War style; 2 or 3 builder runs one after another).
5. Final report (war/FINAL-REPORT.md plus a designed PDF on the Desktop via ~/vpp-latest/tools/pdf-build.py), update PICK-UP.md, run ~/builds/minecraft-play/refresh-mod.sh and get the city and base into the world Ethan plays in "Java Play" (back up first; see NEXT-SESSION.md), then follow war/AT-THE-END.md: stop keep-awake and run `pmset sleepnow` as the very last step.

Rules: never touch ~/builds/minecraft-play from builders; never kill Ethan's play game except by the guard; never send keystrokes to the java window; test gate (memory free at least 30 percent, pressure level 1 or 2, at most 3 full runs per phase, heavy jobs via ~/bin/mac-heavy); reports to Ethan in plain words with only the result, what he should do, and what is not working; chat only, no Artifacts; verify before saying done; run ~/bin/truth-check on every doc; give a timeline only from `~/bin/timeline estimate`. Do not drain his usage: no polling, wait for builder notifications.
