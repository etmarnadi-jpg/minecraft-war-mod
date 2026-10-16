# Ethan's new asks for the Opus 5.5 high session (15 Oct 2026, ~17:30-17:50). The Sonnet 5.5 manager session does NOT do these.

READ FIRST (in order): 1. this file 2. war/PHASE-11E-REPORT.md (if it exists; the Astra fix round) 3. war/PICK-UP.md-style notes: ~/builds/minecraft-java-mods/PICK-UP.md and MAP.md 4. war/PROGRESS.md (Phase 11E, 12, 11D) 5. war/SPEC-03-jet.md and SPEC-03B-jet-view.md 6. ~/builds/minecraft-java-mods/logs/ethan-play-20261015-1735.log (his play log, real evidence) 7. war/SPEC-00-MASTER.md (rules, test gate) and war/NEXT-SESSION.md (standing rules) 8. ~/TRUTH.md

## Ethan's words
- On the jet (done by the 11E builder, not you): "Why the fuck is it so hard to take off, make it easier ... it should be going forward and holding one button to take off."
- "There are still a lot of glitches and a lot of lag and annoying stuff in the game play, and hunger should always be at full bars."

## The asks
(Items 1 and 2 of Ethan's list, the one-button jet take-off and hunger always full, are being done by the 11E builder under the Sonnet manager at Ethan's order of 15 Oct ~17:55; check `git log` and war/PHASE-11E-REPORT.md and do not redo them.)
1. LAG: the play log shows "Can't keep up!" 8 times in 5 minutes, up to 12.8 s behind, at 17:31-17:33 during his war (big tank, tanks, jets, ropes) while a self-test game was also running. The mod's own PerfStats lines look small (soldier avg 1.0-1.7 ms, max 21 ms): measure the whole server tick and the top costs with the flight recorder during a war with the player in a jet and in the big tank at his real settings (REAL=1 launcher flags), including vanilla work the mod triggers (explosions with block drops, 5000-10000 item entities on the ground seen in phase 12, chunk loading along the jet's path, entity count, pathfinding). Separate contention (two games at once) from the mod's own cost. Fix the real causes with ZERO quality loss (same look; e.g. merge or time-limit drop items from mod explosions).
2. "Invalid entity rotation: NaN, discarding." 192 times, the first at 17:15:17 right after jets line up on the runway: find the entity producing NaN yaw/pitch, fix the source, add a guard.
3. "EthanMarnadi01 was expected to be controlling vehicle ...big_tank but was ..." (5x) and "moved wrongly!" (4x) while seated in the big tank: find why and fix if it is our code.
4. GUN_HUMVEE stuck 30-45 s at the motor pool ramp/hill (about 457,62,-630, route point 8/9, stage 20), repeated at 17:33: the known 11B item. Fix if cheap.
5. Anything else that would feel glitchy in a normal war session and is a clear bug in his log.

## State and rules
- The Sonnet manager's plan, in order: 11E Astra fix round (builder, then FROZEN), then the trailer SPEC-13, final report/PDF, copy into Java Play. If 11E is not finished when you start, do not edit the same files at the same time: check `git status` and the process list first; one builder at a time.
- Ethan's play copy is ~/builds/minecraft-play (Spotlight "java play"): never touch it except through ~/builds/minecraft-play/refresh-mod.sh after you installed and verified (cmp) a new jar, and only when the play game is closed; `reset-war.sh` there restores a clean world. war/play-guard.sh closes his play game while a test needs memory.
- Test gate: memory free >= 30%, pressure level 1-2, ~/bin/mac-heavy, at most 3 full runs; builds with ./build.sh and (cd selftest && ./build.sh); back up the installed jar in backups/ before installing; verify with cmp; commit locally with the Co-Authored-By line. Reports to Ethan: only the result, what he should do, what is not working, plain words. Chat only, no Artifacts. Never ElevenLabs. Verify before saying done.
