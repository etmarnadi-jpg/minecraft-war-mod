# PHASE 12: smooth on Ethan's Mac, using the machine's resources (and a rule for every phase before it)

READ FIRST: 1. war/SPEC-00-MASTER.md (R33, rules) 2. this file 3. PICK-UP.md 4. war/PROGRESS.md (all phase facts, especially tick costs logged by earlier phases) 5. launch/launch.py and launch/argv.template.json (JVM flags) 6. every `tick`/`goal`/renderer in src/ (profile before you change)

Ethan, 12 Oct: "making sure it runs very smoothly on the mac, and it utilizes the resources it has on the mac."
The machine: Apple M4 (4 performance + 6 efficiency cores, 10 total), 16 GB shared memory, fanless MacBook Air, 1920x1080 and a 2880x1864 Retina screen. Game: Minecraft Java 26.3, Fabric, JDK 25, mods sodium + lithium + ferritecore + fabric-api. His options today: render distance 8, simulation distance 6, max FPS 140, particles 1 (decreased), biome blend 1, entity distance scaling 0.75, JVM `-Xms1G -Xmx3G -XX:+UseG1GC -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 -XX:MaxGCPauseMillis=50 -XX:G1HeapRegionSize=32M -XX:+DisableExplicitGC -XX:+AlwaysPreTouch`.

## Rule for EVERY phase (also written in SPEC-00 rules)
- Log the cost: each new per-tick system records its average and worst milliseconds per tick in `PerfStats` (a tiny class added in phase 12 if not there, or earlier by the first phase that needs it) and prints one line per minute `[perf] name avg=x.xx ms max=y.yy ms n=...`.
- Budgets: any single system under 1.0 ms average and 4 ms worst per tick; all war systems together under 12 ms average with 150 war entities alive. Scans every 10 or 20 ticks, never every tick; stagger by entity id so 100 units do not all scan on the same tick; cache line-of-sight results for 5 ticks; target search with a spatial lookup limited to a radius, never over all entities of the level.
- Rendering: build meshes (jet, helicopter, parachute, flags) ONCE into reusable arrays, per frame only transform and submit; no allocation per frame (reuse Vector/PoseStack objects); skip rendering beyond the entity render distance; skip animated sub-parts beyond 64 blocks (rotors become a disc).
- Particles and sounds: caps per tick (explosions at most 40 particles per blast beyond 48 blocks from the camera, tracers every 3rd round beyond 80 blocks, ambience sounds at most 1 per 20 ticks), and nothing is sent to players more than 128 blocks away (use the `sendParticles` distance overload, not the force overload, for far effects).

## Phase 12 work (after phase 11, before the bug hunt)
1. Profile: run the scripted war (SPEC-11 T-F2) with `PerfStats` and the JVM's `-XX:+UnlockDiagnosticVMOptions` free tools (or Java Flight Recorder: `-XX:StartFlightRecording`, read with `jfr print --events jdk.ExecutionSample`) and record in PROGRESS.md the top 10 costs on the server thread and on the render thread, with the numbers. Fix the top 5 real costs, re-measure, write before/after.
2. Targets (measured in the test game at Ethan's own settings, 1920x1080 window, during the full war with 150+ entities, the player flying a jet over the city at cruise, then riding the big tank): client average FPS at least 60 and the slowest 1 percent of frames no worse than 25 FPS; server: 20 TPS average, no tick over 100 ms more than once per minute, no "Can't keep up!" line; memory: the game heap stays under 85 percent after the war and the Mac's memory pressure stays green while only the game runs. If Sodium/Lithium make the numbers, keep them; do not add other mods. If the targets are missed, say the real numbers in plain words; do not claim a pass.
3. Use the machine: 
   - Heap: change the game's JVM to `-Xms2G -Xmx5G` for Ethan's play launcher (`launch/launch.py` and its argv template) and keep `AlwaysPreTouch` off if startup stalls; the test game stays -Xmx2G. Keep G1 with `MaxGCPauseMillis=30`, add `-XX:+UseStringDeduplication` only if measured useful, `-XX:ParallelGCThreads=4` `-XX:ConcGCThreads=2` (the 4 performance cores), and `-XX:+UseTransparentHugePages` only if the JVM accepts it on macOS. Measure GC pauses (`-Xlog:gc`) before and after; keep what helps.
   - Threads: heavy but side-effect-free planning (target scoring, path planning for AI tanks, the city/base site scoring in Phase 10, radar snapshot building) can run on a worker pool of 3 threads reading from a copy of the data taken on the main thread; results are applied on the main thread. Never touch the world (level/blocks/entities) off-thread. Add `WarWorkers` with a bounded queue and measure that it reduces main-thread ms.
   - Chunk work: the city/base builder uses the per-tick budget from SPEC-10 but measured: adjust the block count per tick so the tick stays under 25 ms while he plays.
   - Graphics defaults for the war: leave his options alone except allow the mod to lower `entityDistanceScaling` only through a commented, optional `/warperf low|normal|high` command (low: render 6, sim 5, particles minimal, distance culling 0.6; normal: his current; high: render 12, sim 8) so he can pick; the default stays his current values.
4. Memory: after the full scripted war the memory used by the war classes' static lists (`Projectiles.LIST`, smoke clouds, parachutes, dead unit references, radar snapshots, medals) returns to baseline (log heap after `System.gc()` before and after the war: grows by under 60 MB).
5. Thermal: the fanless Air throttles: run the war test 3 times back to back (about 10 minutes of load) and compare FPS in run 3 to run 1; report the drop in plain words. If it drops more than 25 percent, reduce the cost further or lower the default entity render distance for AI vehicles.
6. Ethan's play session: confirm that while his game runs in the foreground and the test game runs muted and backgrounded, his game holds at least 40 FPS average in a normal scene (let the selftest measure a second client? no: measure the real game's FPS from its log/debug overlay file if available; otherwise say not verified).

## Checks
T-P1 `[perf]` lines exist for every war system; budgets above are met (table in PROGRESS.md).
T-P2 Targets in 2 are met or the true numbers are written.
T-P3 JVM change applied and the game starts with the new flags, `ps` shows them; GC pause log before/after.
T-P4 Worker pool: main-thread ms before/after for the AI planning; no world access off-thread (grep for it and review).
T-P5 Heap growth after the war under 60 MB.
T-P6 Thermal: 3 runs, FPS drop reported.
T-P7 All earlier tests still pass (62+ ...): performance work must not break behaviour.

## Done = checks pass, installed through the stage/watcher route, report written in plain words (result, what Ethan should do: pick `/warperf` level if he wants, what is not working).
