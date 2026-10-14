# MINECRAFT JAVA MODS: PICK-UP and everything learned (updated 13 Oct 2026)

**WAR MOD (12 Oct 2026): phase 1 (guns) DONE and installed; phase 2 (tank/car climbing, crater, tank cannon + F rockets, tank HP 600) DONE and installed; phase 3 (fighter jet + missiles on F, bomb on Space, pilot gear) DONE and installed (21:52 12 Oct; results in `war/PHASE-3-REPORT.md`); phase 4 (big tank, 3000 HP, climbs 9, big gun + crater it drives out of, 4-rocket F salvo, bullet-proof cabin for 5) DONE and staged 02:46 13 Oct (results in `war/PHASE-4-REPORT.md`); phase 5 (soldiers: rifleman, gunner, officer, pilot in camo or black, 3D gear and guns, sides MILITARY/CITY/NONE, peace/war, orders GUARD/ADVANCE/RETREAT/HOLD, big tank crew fire, the player's guns in 3D) DONE and staged 04:51 13 Oct, pose fix round (bent-elbow AK aim, bigger AK, machine gun on a sling with fists on its top handles) re-staged 05:30 13 Oct, installs when his game closes (results in `war/PHASE-5-REPORT.md`, API in `war/PROGRESS.md`); phase 6 (the city's side: swordsman and knight defenders in 3D armour, golems buffed to 500 HP, a 3D cannon with flak and a 3D catapult throwing burning boulders, `/warspawn defender|cannon|catapult|golem`, small tank crater settling, held F on time) DONE, full test 145 PASS 0 FAIL, installed 08:00 13 Oct (results in `war/PHASE-6-REPORT.md`, API in `war/PROGRESS.md`); phase 7 (helicopters: fly it yourself, 4 door guns, the black-and-gold Captain you call with `/warcaptain`, AI pilots and gunners, paratroopers with parachutes, crash and crew thrown out) DONE, installed 11:54 13 Oct (results in `war/PHASE-7-REPORT.md`, API for phases 9-11 in `war/PROGRESS.md`); phase 8 (more units: medic, sniper, engineer, the player's sniper rifle, gun and troop Humvees in tan/olive, troop truck, howitzer; the city's archers, ballista, trebuchet, cleric, militia waves; `/warspawn` for each) built 13 Oct, the phase 8 checks all PASS in the quick run (`BCTEST_ONLY=more`, 33 pictures in `war/screens/phase8-*.png`), plus Ethan's gun raise (13 Oct: pistol 8/17, AK 8/45, MG 6/200, sniper 20/8; soldiers x0.45; pintle guns stay 4). Full suite on the final code: 172 PASS 0 FAIL before mac-heavy stopped it, the rest PASS in the quick run; installed 19:14 13 Oct (results in `war/PHASE-8-REPORT.md`, API in `war/PROGRESS.md`); phase 8B (Ethan's 13 Oct asks: jet pilot's view with C for chase views; the helicopter open on both sides with a bigger cabin and wider gun arcs; every vehicle roomier, right-click any seat, B swaps seats, Shift exits safely on either side; faster cars, Humvees, truck, tank and helicopter) built 13 Oct, full suite 201 PASS 0 FAIL, installed 23:06 13 Oct (results in `war/PHASE-8B-REPORT.md`); phase 8C (walk-in big tank, SPEC-04B: 14 x 8 x 28, clear untinted glass on all 4 walls and the roof, walk around inside while it drives, crew that really drive, aim, load and fire, 4 machine gunners at the glass, medic corner and ammunition rack, 2 small tanks that roll out of the back ramp and back in, B = the driver drives where you look) built 14 Oct, full suite 228 PASS 1 FAIL (old jet HUD timing T-J10c), walk quick run 31 PASS 0 FAIL, installed 03:18 14 Oct (results in `war/PHASE-8C-REPORT.md`); phases 9+ not started.** Ethan plays while we build: never close his game, never write to the real mods folder while it runs (rules in `war/PROGRESS.md`, "Ethan plays while we build"). Selftest: `./build.sh`, `(cd selftest && ./build.sh)`, `selftest/run-bg.sh` (tests the build output, never takes focus, muted, 2 GB). Read `war/SPEC-00-MASTER.md` first; phases are `war/SPEC-*.md`; progress in `war/PROGRESS.md`. One builder at a time.

Folder: `~/builds/minecraft-java-mods/` (old names `~/builds/minecraft-bedrock-controls` and `~/builds/minecraft-window-fix` are symlinks to it). Everything for Ethan's Java Minecraft lives here: the main mod, the window-fix mod, the launcher, the self-test, backups, copies of what is installed.

READ FIRST (in order): 1. this file  2. README.md (feature list)  3. src/ethan/warmachines/Village.java  4. src/ethan/warmachines/WarMachines.java (join handler, /warkit, /warclean, /villagecheck)  5. selftest/src/ethan/bctest/mixin/TestMixin.java

## Folder map
- `src/`, `res/`, `tools/gen_assets.py`, `build.sh`: the Fabric mod `bedrockcontrols` v2.0.0 (id also `warmachines`). `./build.sh` builds, `./build.sh --install` copies the jar into `~/Library/Application Support/minecraft/mods/`.
- `windowfix/`: second small mod (windowfix-1.0.0.jar), its own README.
- `launch/launch.py`: starts the game directly (no launcher window), optional arg = world name. `~/Applications/Java.app` (Spotlight "java") runs it. Copy of the app in `installed-copies/Java.app`.
- `selftest/`: scripted end-to-end test (`selftest/build.sh`, then `WORLD="Claude world" ARGV=<argv json> selftest/run.sh`); works in a throwaway copy in `testrun/`.
- `backups/Claude-world-before-reset-2026-10-12`: the world before the 12 Oct reset.
- `installed-copies/`: copies of the 6 jars in the mods folder, `options.txt` (his keys).
- `PLAN-guns-car-tank.md`, `deps/`, `out/`: older plan, libraries, build output.
Game folder: `~/Library/Application Support/minecraft/` (call it M). Worlds in `M/saves/` ("Claude world" is the one we use; "Ethan's world" is his own, never touch). Mods in `M/mods/`: bedrockcontrols, windowfix, fabric-api 0.162.0+26.3, sodium, lithium, ferritecore.

## What exists
- Minecraft Java 26.3 (unobfuscated), Fabric, JDK 25. His keys: F = hit, R = use, Shift = shield/sneak, Q = drop.
- Weapons (war phase 1, 12 Oct): pistol (breaks exactly one block), AK, machine gun, each with a magazine and reload (V, or by itself when empty), infinite spare ammo, ranges 200/300/300, bullets never explode; tank, car. The rocket launcher is no longer given to or usable by the player (rockets are for tanks). Kit given on every join and respawn; `/warkit` gives it again; `/warclean` clears the bag except food, weapons, vehicles. Fire on guns toned down 12 Oct (machine gun flash 1, AK 2, pistol 1, muzzle light 6) in `Shooting.java` + `ModItems.java`.
- Mask of Doom (R toggle, doom armour, 200 HP, locked-height hover HOVER=40, F tap/double/hold, Shift+Space dive and quake, green beam `BeamFx.java`). PAUSED by Ethan on 12 Oct: leave installed, do not work on it.
- Village (`Village.java`): runs on JOIN when the marker file `M/warvillage.once` exists (deleted when used). It scores 1089 patches (150-block grid, +-2400) for flat dry grassland, forceloads and places up to 4 `village_plains` near the best one (retry until the place command works), spawns ~20 extra iron golems beside villagers, sets world spawn and spawn point on a village street (dirt path), teleports the player there. Log lines `[village] ...`, last one `DONE`. `/villagecheck` (also run automatically 15 s after each later join) logs heights, villagers, golems.
- Hitting an iron golem makes every golem within 128 blocks hunt that player for 2 minutes (`Village.provoke`, called from ALLOW_DAMAGE in WarMachines).
- Rescue: a player who falls out of the bottom of the world goes back to the village spawn (`Village.rescue`, site kept in `M/warvillage.site`).
- Result 12 Oct 16:27: village at (749,88,-1949), 32 villagers and 20 golems within 250 blocks, kit verified in the saved player data.

## How to reset the world and rebuild the village (done 12 Oct)
1. Close the game: `pkill -TERM -f "FabricMcEmu.*Application Support/minecraft"`, wait until `pgrep -f` of the same is empty. NEVER swap the jar while the game runs.
2. Back up: `cp -R "$M/saves/Claude world" backups/<name>`.
3. Wipe: in `saves/Claude world` delete `dimensions/minecraft/overworld/{region,entities,poi}`, `players`, `session.lock`; delete `M/warvillage.site`. (Same seed comes back; terrain is hilly.)
4. `./build.sh --install`, `touch "$M/warvillage.once"`, `nohup /usr/bin/python3 launch/launch.py "Claude world" &`.
5. Watch `M/logs/latest.log` for `[village] DONE`. About 20 s after the world loads.
`pauseOnLostFocus` is now false in options.txt (done 12 Oct). If it is true the game pauses when its window is not in front and the village build stalls.

## Lessons learned (the non-obvious ones)
- `/place structure` (and village generation) builds at the NATURAL noise height and ignores blocks you changed. Levelling the land first leaves the village floating above the flat plate; Ethan walked off it and "fell through the ground". Place on natural land, choose the flattest spot, never level.
- `/place structure` fails with "That position is not loaded" unless the chunks are loaded: `forceload add` the area, wait ~40 ticks, retry, then `forceload remove`. Check the command result; do not assume.
- Never run heavy loops in one tick (server shows "Can't keep up"): queue small Runnables, one per tick (`Village.TASKS`).
- Terrain probing without loading chunks: `ChunkGenerator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, randomState)` and `ServerLevel.getUncachedNoiseBiome(x>>2, 16, z>>2)`. `RandomState.sampler()` does not exist.
- Commands from mod code: `server.getCommands().getDispatcher().execute(cmd, server.createCommandSourceStack().withLevel(l).withSuppressedOutput())`; it throws on failure, so catch and log it. `performPrefixedCommand` swallows errors.
- Marker files in M (`warclean.once`, `warvillage.once`) consumed on JOIN are a reliable way to make the running mod do a one-time job after a restart.
- Entity NBT edit for private-setter entities (BlockDisplay): TagValueOutput.createWithContext -> `e.saveWithoutId(out)` -> `out.buildResult()` -> merge -> `e.load(TagValueInput.create(...))`. `block_state` must be a string.
- Iron golem anger: `setTarget`, `setPersistentAngerTarget(EntityReference.of(p))`, `setPersistentAngerEndTime`, `setPlayerCreated(false)`, `setPersistenceRequired()`.
- Do not replace the mod jar under a running game, and never close Ethan's game to do it: `./build.sh --stage` and the watcher installs it when he closes it. Test runs test the build output, not the installed jar.
- Foreground `sleep` is blocked in the Claude shell: use a bounded `for ... sleep 5` loop in one command (under the time limit) or a Monitor.
- Test results depend on the saved world (rock between player and target made tests 2, 5, 9 fail): tests clear their own corridors now.
- Computer use cannot see the game: the "Minecraft" app it grants is the launcher, so screenshots are black. Verify with logs, `/villagecheck`, and by reading the world files (a small Anvil reader was used: region files `dimensions/minecraft/overworld/region/r.X.Z.mca`, palettes hold plain strings in 26.x).
- Python `sed -i ''` with `|` in patterns failed: use Python for file edits. A bad Python slice once duplicated half of Doom.java: always recompile and diff after scripted edits.
- Flight: use a fixed target height (lock Y at take-off) not a per-tick follow of the ground, or it wiggles up and down.
- The 401 / Realms errors in the log are only the old login token; singleplayer works. Servers/Realms need the official launcher opened once.

## Tests
Last full self-test before the village work: 47/47. Later runs: test 34 (Shift+Space quake) and 23 (rocket hole) fail intermittently, cause not found. Doom is paused, so not chased. The village itself has no self-test; it was checked by log and by reading the world files.

## Not verified / known gaps
- Nothing was hand-played by Claude; only scripted tests, logs and world files.
- The land is hilly (best flatness score 30.8 of 1089 patches), so the villages sit on hills; one of the four is on a hill about 50 blocks higher.
- Third-person view of the green beam shows nothing (first person is fine).
- README.md only has a short note about the village; this file is the newest record.

## Play copy (13 Oct)
~/builds/minecraft-play = Ethan's own frozen copy (Spotlight "java play"). Build/agents/tests use only the real folder and testrun/. Refresh its mod jar with ~/builds/minecraft-play/refresh-mod.sh (needs the play game closed).
