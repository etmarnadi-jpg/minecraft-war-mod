---
name: selftest-picture-timing
description: Short-moment selftest pictures (cannon firing, catapult throw) need /tick freeze before Screenshot.grab; mac-heavy may kill a full run on swap growth
metadata:
  type: project
---

Pictures of short moments catch the wrong frame unless ticks are frozen: Screenshot.grab copies the last drawn frame. The selftest (phase 6, 13 Oct 2026) freezes with `/tick freeze`, waits 3 client ticks, grabs, then unfreezes (FREEZE_PICS in TestMixin picStep).

**Why:** full runs 1-3 of phase 6 caught the catapult/cannon one tick early or late; freeze fixed it in city runs 4 and 5.

**How to apply:** for any new "moment" picture, add it to FREEZE_PICS and pick a ready window (e.g. recoil 0.7-0.9) rather than a single tick. Also: `~/bin/mac-heavy` can stop a full run when swap grows fast; if the gate in [[test-run-memory-gate]] still passes, restart once.

Phase 11C: a picture of something small and moving far off (a man on a helicopter rope) failed from fixed cameras (a roof
in front, then the camera inside a wall). What worked: move the camera to the subject. Search spots ~18 from it at
several angles, keep only spots in air with a clear client raycast to every part (rope middle, heli, man), then shoot
~8 ticks later only if the subject is still there (WarTests `ropeView`). Related: [[builder-handback-trap]].
