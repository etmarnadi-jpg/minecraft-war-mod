---
name: perf-measurement-traps
description: FPS/tick measurement traps in the test game (AFK frame cap, war-to-war variance, jcmd perturbation, jfr stack depth) found in war phase 12
metadata:
  type: project
---

Test-game FPS is worthless unless the AFK cap is off: Minecraft caps at 30 FPS after 60 s with no input and 10 FPS after 10 min (`inactivityFpsLimit`), and the selftest gives no input. PerfTests calls `mc.getFramerateLimitTracker().onInputReceived()` every tick and logs "frame cap now 140 (NONE)".

**Why:** phase 12 (15 Oct 2026) lost five runs (8-10 FPS everywhere, even looking at the sky) before this was found.

**How to apply:**
- Any new FPS check: confirm the cap line says NONE before trusting a number.
- AI wars differ hugely run to run (items on the ground at minute 4: 5000-9800; server tick avg 22-38 ms). Compare two jars by flight-recorder shares (`jfr print --stack-depth 300`; default depth 5 hides callers), not by one war's FPS each.
- `jcmd GC.class_histogram` during a measured war makes 250-450 ms ticks: take histograms in a separate run.
- T-G5b (gun swap cancels reload) and T-M5 (howitzer wall 80%) are timing/random flakes in full runs; see [[selftest-race-traps]].
