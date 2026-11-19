---
name: selftest-arena-traps
description: Selftest traps found in phase 8B - leftover blocks from an earlier check or stage (full-run-only), the Mask of Doom left on, crosshair checks that "click anyway"
metadata:
  type: project
---

Four things made phase 8B (13 Oct 2026) checks pass or fail for the wrong reason:
1. A check that builds blocks (the T-O1 gunners' 6-high stand) must remove them; later checks spawned machines inside the stone, so the see-through check passed on a stone wall and every Shift exit failed.
2. The player can arrive at a stage with the Mask of Doom on (saved world or an earlier step): he hovers 40 up in survival and green aura squares fill the pictures. Turn it off at the stage start (`Doom.deactivate(np, false)`), as JetViewTests and the big tank stage do.
3. The full run and the quick runs use different arenas, and an earlier stage's build stays: the jet view runway (25 up, x -100..100) roofed the open-vehicles arena only in full runs, so the "above" and "pads" pictures showed the runway, not the helicopters, while quick runs looked fine. Stages now remove what they build; always look at the full-run pictures too.
4. A right-click check that "clicks anyway" when the crosshair misses proves nothing about the crosshair; count crosshair hits in the PASS rule.

**Why:** each looked like a game bug until a debug line showed the player's and camera's real position.

**How to apply:** when a selftest result looks odd, first log where the player and camera are (`mc.gameRenderer.mainCamera().position()`) and what blocks are around, before changing game code. See [[selftest-picture-timing]].
