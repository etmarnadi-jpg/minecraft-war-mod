# PROGRESS (builders append here; changed numbers go here with the reason)

No phase has started. Specs SPEC-00 to SPEC-08 written 12 Oct 2026. The build waits for Ethan's go because the week meter was at 85 percent on 12 Oct (pace line about 60 percent), and the week resets Fri 16 Oct 03:59.

## Phase 1 (guns): DONE 12 Oct 2026 (builder, Claude Opus 5.5)
Result: selftest 62 of 62 PASS (47 old + 15 new) in runs 3 and 4, both on the final jar. Run 1 failed T-G2a (machine gun too slow, which led to the server-driven trigger below) and 32b (flaky Doom test); run 2 failed only the stricter client-tick rate check, replaced by a server-tick check. Jar installed with the game closed (`cmp` built jar = installed jar).

Numbers: exactly SPEC-00 (pistol 6 dmg/6 ticks/mag 12/reload 30/spread 0/one block/range 200; AK 5/3/30/45/1.2 deg/no blocks/300; MG 4/2/100/70/2.4 deg/no blocks/300). No number changed.

Measured: 20 HP zombie (natural armour 2) dies to 5 AK hits, 4 pistol hits, 6 machine gun hits. Fire rate exact in server ticks: AK 30 rounds in 87 ticks, MG 100 in 198, pistol 12 in 66-67. Reloads 45 / 70 / 30 ticks exactly.

Facts later phases need:
- `Shooting.shoot(LivingEntity shooter, from, dir, range, spreadDeg, damage, blastPower, sound, pitch, volume, flash)` works for any shooter (soldiers, jets). Player shooter = `playerAttack`, anything else = `mobAttack`. ServerPlayer overloads kept (10 and 11 args). blastPower: > 0 = explosion (ONLY the tank cannon still passes 6.0, `Tank.fireCannon`; Phase 2 replaces it), 0 = bullet (spark, puff, hit sound, nothing broken), < 0 = pistol (exactly one block). `Shooting.shotsFired` counts every shot (self-test).
- `GunItem.magazine`, `GunItem.reloadTicks` (set with `withMagazine`). `ModItems.SOLDIER_DAMAGE` (0.7) and `SOLDIER_EXTRA_SPREAD` (1.5) are there for Phase 5.
- Magazines live in `Weapons` per player UUID per gun item (`Weapons.Ammo{inMag, reloadDoneAt, reloadStartedAt}`); `Weapons.ammo(p, gun)`, `Weapons.refill(p)` (join, respawn), `Weapons.tick` (END_SERVER_TICK: finishes and cancels reloads, auto-reload of an empty gun in hand, keeps firing while the trigger is held, sends the ammo display). Soldiers (Phase 5) need their own magazine: copy `Ammo`, do not key it by player.
- Fire rate is now set by the server: a FirePayload marks the trigger held for 2 ticks (`TRIGGER_GRACE`), and `Weapons.tick` fires whenever the gun is ready. Before this, packet timing made the MG fire about 1 shot per 3.3 ticks instead of 2. After letting go of R at most one extra round can come out.
- `Weapons.gunOf(stack)` returns null for the rocket launcher: players cannot fire it even if they `/give` it.
- New payloads: `ReloadPayload` (client to server, V key), `AmmoPayload(item, inMag, magazine, reloading)` (server to client, sent only on change). HUD = Fabric HUD API: `HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, ...)` in `client/WarMachinesClient.java`, draws with `GuiGraphicsExtractor.text(font, s, x, y, 0xAARRGGBB, true)` (alpha must be FF or the text is invisible). `WarMachinesClient.hudText/hudColor/hudDrawnAt` exist for tests.
- Key mapping: `KeyMapping.Category.register(Identifier("warmachines","war_machines"))`, `new KeyMapping("key.warmachines.reload", InputConstants.Type.KEYBOARD, InputConstants.KEY_V, CATEGORY)`, `KeyMappingHelper.registerKeyMapping`. MC 26.3 has no GLFW (it is SDL3): no `org.lwjgl.glfw`, no `options.hideGui`; `SoundEvents.CROSSBOW_LOADING_*` are Holders.
- V is also bound to the vanilla debug key "key.debug.dumpVersion" in Ethan's options.txt (a debug key, works only with the debug modifier); the Controls screen may show V in red. Not checked by hand.
- Rocket launcher: removed from `giveKit`, creative tab, recipe (gen_assets.py deletes `rocket_launcher.json`), kept-items list of `/warclean`; `WarMachines.sweepRocketLaunchers(p)` removes it from bag, hands, carried slot and ender chest on join, respawn and `/warkit` (logs `[war] took N rocket launcher(s)`). Item still registered, name "Rocket Launcher (retired, tanks only)". `Projectiles.Kind.ROCKET`, `Shooting.rocket`, `RocketLauncherItem` kept for the tanks.
- Recipes now 8 (was 9).

Old tests adapted (none retired):
- 0: kit check no longer asks for a rocket launcher; new line T-G6a checks there is none after joining.
- 7: inverted: AK bullets no longer explode, the glass must still be there.
- 16: 8 recipes, none for the rocket launcher.
- 17: kit after respawn must have NO rocket launcher.
- 20: bullets kill the cow, then `Shooting.blast(1.2)` goes off where it fell (drops must survive). Before, the bullet itself exploded.
- 22a: label "small blast" (it always called `Shooting.blast` directly).
- 23: the rocket (`Projectiles.launch ROCKET`) is fired without putting the launcher in the hand; still blows the huge hole.
- Flaky: 32b (Mask of Doom beam pieces) failed once (0 pieces) in run 1 and passed in runs 2, 3, 4. Doom code was not touched. 34 and 23 passed in all runs.

New tests (TestMixin `gunTests`, start at doom t=670, i.e. n=1270, on a stone platform 30 blocks above the respawn point):
T-G1 AK magazine with R held, T-G2a machine gun, T-G2b pistol (each: exact rounds, no round while reloading, one dry click, auto reload time, fires again with no new press, fire rate in server ticks), T-G3a hits to kill, T-G3b 30 AK + 30 MG shots break no stone, T-G4 pistol one block through `Weapons.handleFire`, T-G5a-d V key / swap cancels / full magazine does nothing / cancelled reload stays cancelled, T-G6a-d no launcher after join, after `/warkit`, in no creative tab, after respawn (keep_inventory on) plus magazines full after respawn, T-G7 HUD text while firing and reloading (screenshots `testrun/screenshots/hud_ak.png`, `hud_reload.png`, looked at: white "AK 24/30" and orange "AK 0/30  RELOADING" bottom right above the hotbar line).

How to run the selftest now: close the real game, `./build.sh --install`, `(cd selftest && ./build.sh)`, then `selftest/run-bg.sh` (about 2.5 minutes). It writes the launch command to a private temp file, starts the game with `SDL_MAC_BACKGROUND_APP=1` (the game never takes the mouse or keyboard; a watcher logs and hands focus back if it ever does: in all 4 runs it never did), wraps it in caffeinate and mac-heavy, prints the [BCTEST] lines. `selftest/run.sh` now waits up to 450 s (was 180).

Backups made before the first install: `backups/phase1-2026-10-12/` (installed jar + "Claude world"), `backups/phase1-src-before/` (src, res, tools, README, selftest source).
The real game (paused since 17:38) was closed at 18:03 to install; it was NOT reopened.
Git: the folder had no git repository; phase 1 created one (local only, `.gitignore` leaves out jars, worlds, test runs, backups, libraries) and made the first commit.

## Phase 2 (vehicles: climb, crater, tank cannon and rockets, damage scales): DONE 12 Oct 2026 (builder, Claude Opus 5.5), installed on his next game close
Result: every new check passes (T-V1a-d, T-V2a-b, T-V3a-b, T-V4a-c, T-V5a-c, T-V6; T-V7 = the old tank/car tests 10-15, 24-26 pass). Run 8 (final code): 70 PASS, 5 FAIL, all 5 in old or phase 1 checks that time out when the test game is slowed by Ethan's game being open (30, 31, 32 Doom, T-G1, T-G7; 40 SKIP for an unloaded far chunk). Each of those passed in other runs: run 1 (before his game was open, phase 2 code minus the later fixes) had every old and phase 1 check passing; run 4 (his game open) had every old and phase 1 check passing. NOT yet proven: one run with everything passing on the final code; do it when his game is closed. The jar under test and the staged jar are built from the same source (the hash differs only by zip timestamps).
Install: staged (`./build.sh --stage`, `cmp` staged == built); `war/install-when-closed.sh` (running, pid in `war/install-when-closed.pid`) installs it when he closes his game. The old installed jar (phase 1 + early phase 2, installed 18:39 before his game opened at 18:44) is what he is playing now.

Numbers: exactly SPEC-00/SPEC-02 (tank HP 600, climb 7, car climb 3, cannon soft 12 + 2 x 6 within 6 blocks, direct 60, 24 ticks; rockets salvo 2, direct 25, soft blast 5, 300 blocks, 50 ticks; tank bullets x0.2, explosions x0.5, golem x0.5). Choices the spec left open: "other" damage (fall, lava, mob hits other than golems) to the tank x0.2; the car keeps x0.6 for everything; climb lift 0.32 blocks per tick; tilt 35 degrees max, smoothed 0.25 per tick.

Measured (run 8): tank on a 3 wall in 25 ticks, 7 wall in 38-41 ticks (tilt 34.9), car on a 3 wall in 20 ticks; 9 wall: obstacle reads 8 (= above the limit 7, the count stops at limit+1), tank stays at the foot; AI autopilot tank on a 7 wall in 39-41 ticks. Crater in 16-deep stone: 7-10 deep under the impact (deeper than the spec's "about 5 to 6", because the soft blast treats stone like dirt), far rim 28-32 blocks out; tank and driver lose 0 health; tank drives down 7-8 blocks and out the far side in 66-84 ticks. Deepest hole escaped: 8 blocks. 10 AK bullets = 10.0 damage; 100 AK bullets: 600 -> 500. Old test 23 rocket hole: 123-128 blocks of 1331 (was the huge one).

Facts later phases need:
- `Machine.maxClimb()` is abstract (car 3, tank 7; BigTank 9 and Jeep/Truck 3 just override it). `Machine.climbLift()` (default 0.32; big tank should return 0.25).
- Climb assist: `Machine.climbAssist(boolean drivingForward)` must run on the side that MOVES the machine, before it moves: a player-driven machine is client-authoritative (`isLocalInstanceAuthoritative()`), so for a player it runs on the driver's own game in `tickRidden` (NOT on the server as SPEC-02 said); for the AI it runs on the server. `obstacleAhead()` counts the solid column 0.25-1.5 blocks beyond the front edge (corner-aware) up to maxClimb+1. If a lip of the wall hangs over the front (crater walls), it lifts straight up, or backs out 0.15 per tick first. Public fields `climbing`, `tilt`, `tiltO`, `lastObstacle`, static `climbsStarted`.
- AI driver: `machine.autopilot(float wantedYawDegrees, float throttle0to1)` (lasts 5 ticks; call it every tick or every few ticks), `autopilotStop()`. The machine's MoveControl is `Machine.Autopilot` (Mob.serverAiStep is final and vanilla MoveControl zeroes zza while waiting, so it is replaced): it turns at turnPerTick, drives, and calls climbAssist. Phase 11 AI tanks only need to call autopilot.
- Tilt: synced float `DATA_PITCH` (`syncedPitch()`); the renderer rotates the model about its rear bottom edge (`VehicleRenderState.pitch`, `length`). For a player driver the server guesses the climb from positions (rise over 4 ticks > 0.8 and more than the flat distance), so other players see the tilt.
- Damage scales: override `bulletScale()`, `explosionScale()`, `golemScale()`, `otherScale()` in Machine subclasses (0 or less = immune: `hurtServer` returns false). Bullets are recognised by `Shooting.SHOOTING`, explosions by the damage type tag IS_EXPLOSION. Shell and rocket DIRECT hits use the explosion damage source (a tank takes x0.5 from them). Punch-to-pack (hit twice) only counts hits that are neither bullets nor explosions. TODO comment for the phase 5 `Side` interface is in Machine.
- Tank numbers are methods (`cannonPower`, `cannonExtraBlasts`, `cannonExtraPower`, `cannonDirect`, `cannonCooldown`, `rocketSalvo`, `rocketCooldown`, `rocketDirect`, `rocketPower`, `rocketRange`, `gunHeight`): BigTank overrides them. `Tank.fireCannonAt(LivingEntity shooter, Vec3 aim)` and `fireRocketsAt(LivingEntity shooter, Vec3 aim)` work for AI gunners (false while reloading); `fireCannon(ServerPlayer)` / `fireRockets(ServerPlayer)` aim at the crosshair. Static `Tank.salvos`, `lastSalvoAt`.
- `Shooting.shell(LivingEntity shooter, from, dir, range, spreadDeg, direct, mainPower, extraBlasts, extraPower, extraRadius)`: instant-hit shell, soft blast + extra blasts (random 0.4-1.0 x radius, 0-2 blocks down). Statics `shellsFired`, `lastShellImpact`. `Shooting.NoSelfHarm` now also gives zero knockback to the shooter, its vehicle and everyone riding it.
- `Projectiles.launchRocket(LivingEntity owner, from, to, direct, power, range)` (any shooter; life = range / 4 blocks per tick). `Projectiles.launch(ServerPlayer, Kind, from, to)` kept (ROCKET goes to launchRocket; Doom balls unchanged: direct 30 / 120). The old rocket (13 + 6 x 5.5 blasts) is gone: one soft blast of `power`. Self-test counters `launched`, `exploded`, `expired`, `unloaded`, `ownerGone`, `lastBlastAt`.
- `AltFirePayload` (warmachines:alt_fire, client to server, no data): sent every tick while the attack key (F) is held and the player drives a Tank; the server fires `Tank.fireRockets` if the sender is the tank's controlling passenger. BigTank (phase 4) must be added to both checks (`WarMachinesClient.drivingTank`, the receiver in `WarMachines`).
- F while driving: `WarMachinesClient.hides(mc, key)` hides the attack key from vanilla (through `KeyMappingMixin.isDown`) and its clicks are eaten in the client tick, so F never hits or mines from a tank; `DoomClient.raw(key)` still reads the real key. In the background test only clicks can mine (continueAttack needs a grabbed mouse), so T-V4a uses creative mode as the control.

Old tests adapted: 23 (the tank rocket now blows a hole of 20..500 blocks of 1331, not the huge one). No test retired.
Selftest changes: vehicle tests start after T-G7 (gTest 8). Arenas: `va` = 60 above the player, `vb` = va + 40 z (16-deep stone for the crater). The rocket target has a 10-thick stone floor and backstop (a thin floor let the second rocket of a salvo fly out through the first one's hole into unloaded land). T-V4c times the 60-tick hold in SERVER ticks. Screenshot: `testrun/screenshots/tank_climb.png`, copy in `war/screens/phase2-tank_climb.png` (third person, the tank against the wall, nose up about 30 degrees).
Backups: `backups/phase2-2026-10-12/` (the jar installed before phase 2 + "Claude world"); `testworld/Claude world` = the same world, used by the selftest.

## Ethan plays while we build (rules from the session manager, 12 Oct 2026; every later builder follows them)
1. NEVER close, kill or restart Ethan's real game (the java process with `--gameDir ~/Library/Application Support/minecraft`). There is no "close the real game" step any more.
2. NEVER write to the real mods folder while his game runs. `./build.sh` builds; `./build.sh --stage` also copies the jar to `staged/bedrockcontrols-2.0.0.jar`; `./build.sh --install` now refuses while his game is open. The watcher `war/install-when-closed.sh` (started once with nohup; pid in `war/install-when-closed.pid`; it says "already running" if started twice) checks every 20 s: when a jar is staged and his game is closed, it copies the installed jar to `backups/installed-<time>.jar`, installs the staged one, checks it byte for byte, removes it from `staged/` and logs to `war/install.log`. `war/install-when-closed.sh --dry-run` says what it would do and changes nothing. Ethan gets each phase the next time he closes his game. Tested 12 Oct: dry run with nothing staged, dry run with a jar staged and his game open ("would wait"), and a real install into a fake game folder (`WAR_MC_DIR`, `WAR_STAGED`, `WAR_LOG` override the paths, `--once` does one real check).
3. The selftest tests the BUILD OUTPUT (`bedrockcontrols-2.0.0.jar` in the project folder), never the real mods folder's copy; the other mods are copied (read only) from the real mods folder. The world comes from the stable snapshot `testworld/Claude world` (a copy of `backups/phase2-2026-10-12/Claude world`; his live save may be mid-write), falling back to the real save if the snapshot is missing.
4. The test game is muted (`soundCategory_master:0.0` in the throwaway options.txt), runs with SDL background mode (never takes focus; the focus watcher in run-bg.sh now only looks at the test game's own process id), `-Xmx2G -Xms256M` and no `AlwaysPreTouch`. Before it starts, `run.sh` waits while `kern.memorystatus_vm_pressure_level` is 4 (critical); if pressure turns critical during the run it stops the TEST game only, waits 60 s and runs the whole test again (3 tries). If the test game closes by itself before DONE (happened once, 19:05 on 12 Oct, cause not found, no crash report), it saves the log as `selftest/stopped-early-<n>.log` and runs the whole test again. If `run.sh` itself is stopped (mac-heavy, Ctrl-C), the test game is stopped too.
5. Same tests, same bar, same screenshots. Nothing is skipped or shortened. Note: mac-heavy runs the test game at low priority and stops it if swap grows by more than 1 GB (it did once on 12 Oct with his game open: rerun). With his game open the test game is slower, and some old timing-based tests (2, 12, 21, 30, 31, 32, and 40 SKIP for an unloaded far chunk) failed in some runs that were all passing with his game closed; see the phase 2 notes for which run counts.

## Phase 3 (fighter jet + Ethan's 12 Oct additions: missiles on F, one bomb on Space, pilot gear): DONE, staged and installed in Ethan's game 21:52:40 12 Oct (watcher, backup in `backups/installed-20261012-215240.jar`) (12 Oct 2026, builder Claude Opus 5.5)
Test-run gate (manager, 12 Oct; replaces the withdrawn "swap above about 9 GB" rule, which is NOT a gate because macOS keeps swap-used high): start the test game only when Ethan's game is closed, `memory_pressure` free is at least 30%, and `kern.memorystatus_vm_pressure_level` is 1 (not warn/critical). Before run 6 pressure went to warn (level 2) and the run waited for green.
Runs on the final code (runs 4-6, after run 3 below):
- Run 4: 93 PASS, 3 FAIL: T-J9b and T-J10b (HUD text frozen: the picture code hid the HUD again on the tick after restoring it), T-J12 (armour read before the game applied it). Test bugs, fixed. T-J10a (bomb), T-J4 and T-V3b PASS.
- Run 5: 95 PASS, 1 FAIL: T-J4 "1 round while cooling", a test race (the client thread read the server's round counter at overheat+38 by its own clock, after the server had already cooled at +40). Now counted by the server in game time (`FighterJet.roundsWhileCooling`).
- Run 6 (final mod jar, the one staged): 92 PASS, 4 FAIL, all timing:
  - T-J5b: the test judged the old landed jet from T-J5a (its "impact" numbers were T-J5a's touchdown, 0.232/0.89, no t=10 line) before the busy server had put the pilot into the new jet 40 blocks up. Test fixed (waits until the jet it rides is 30+ up), NOT re-run.
  - T-G1 (AK 30 shots in 93 server ticks, want 87), T-G2a (100 in 209, want 198), 32b (Doom beam 0 pieces drawn): phase 1 code untouched this phase; exact PASS in runs 3, 4 and 5; pressure was at warn right after run 6. 32b is the known phase 1 flake.
- Proven by a run: T-J0, HUD, T-J1, T-J2, T-J2b, T-J3, T-J4, T-J5a, T-J5b (runs 4, 5), T-J6, T-J7, T-J9a, T-J9b, T-J10a, T-J10b, T-J10c, T-J11, T-J12, perf, T-V3b (runs 4, 5, 6).
Real bugs fixed this round:
- Bomb left at zero speed from a player's jet (`releaseBomb` now uses the speed the pilot reports, along the nose): T-J10a lands 0.00 blocks from the ballistic prediction.
- T-V3b, the tank stuck in its own crater (phase 2): stuck at obstacle 3 with climbing false, because the "room to rise" check only tested straight up under an overhanging crater lip, and "room on top" only 0.8 ahead. `Machine.climbAssist` now also tries up to 1.2 back for rising (the lift backs out under the lip) and 0.25-0.8 ahead for the ledge; `climbBlocked` says which check stopped a climb (test log).
- Jet cannon trigger: `JetControlPayload` now carries the trigger every tick; held keeps the guns going for 5 ticks through late messages, released stops them at once (T-J4 60 rounds in 60-62 ticks in runs 4-6; it was 74 under load in run 3).
Run 3 (20:44, code before the last fixes): 90 PASS, 5 FAIL.
- PASS: T-J0, T-J HUD, T-J1, T-J2, T-J2b, T-J3, T-J5a, T-J5b, T-J6, T-J7, T-J9a, T-J10b, T-J11, T-J perf, T-G2a.
- FAIL: T-J4 (60 rounds in 74 ticks), T-J9b and T-J10c (test read synced data one tick early), T-J10a (zero-speed bomb), T-V3b.
Deviation: run 3 was started with swap at 10.1 GB under the old rule (since withdrawn).

Numbers measured:
- Lift-off after 65 ticks; 60 blocks up after 174.
- 90-degree turn in 38 ticks, bank peak 48 degrees; biggest one-tick change: heading 3.0, pitch 2.06, bank 5.5 degrees.
- Stall at 0.60, nose down to -30.8 degrees.
- Landing descent 0.232 with no damage; dive crash 76 damage.
- Missile: 24.8 degrees off the nose, max turn 5.00 degrees a tick, hit after 30 ticks, husk -43 (direct 30 + blast).
- Missile gaps 40/40 ticks, reload exactly 300 ticks. Bomb reload exactly 1500 ticks.
- Bomb blast: 8 plus 3 x 4 within 6.3 blocks, 62 runway blocks gone.
- Perf: jet tick avg 0.024 ms, max 1.98 ms; drawing avg 0.014 ms, max 0.041 ms.
- Mesh 5788 triangles (with 4 missiles and the bomb).

Deviations from SPEC-03 (choices made, keep them unless Ethan says otherwise):
- A player in the jet is not drawn; the jet draws its own pilot piece (helmet, visor, oxygen mask, hose, harness). The mixin hides ANY living entity riding a jet, so AI pilots work the same way.
- Mesh 5788 triangles (the spec's budget was smaller; perf is far under R33).
- Third-person camera distance 17 in the jet.
- The jet uses `setNoGravity`; its own flight model does the lift and fall.
- A player's jet is client-authoritative: the pilot's game moves it and reports throttle, speed, bank, gear and crash damage through `JetControlPayload`. The server moves it when empty or AI-flown.
- Tests set throttle and speed directly in places, instead of only holding keys.
- Missiles and bombs live in the `Projectiles` list (server). A plain `Ordnance` entity (not saved, not hittable) is only their visible model and is moved to the shot every tick.
- Wing-root cannon muzzles are not visible in first person; the tracers are.
- ROLL_RATE is 5.5 degrees a tick (the smoothness check wants 6 or less).
- Missile lock picks a living entity within 150 blocks and within 3.5 degrees of the crosshair, in sight.
- Bomb gravity 0.08 a tick; it leaves at the jet's speed along the nose.
- Pilot gear armour: helmet 2, suit 3, trousers 2, boots 1.
- The pilot gear is NOT a recipe; it comes in the kit and the creative tab.

Lessons (non-obvious):
- A Mob's LookControl resets xRot to 0 every server tick. Override it (`resetXRotOnTick` false), or a server-flown jet (empty after an eject, or AI) can never pitch.
- Selftest race: `jetNext()` resets the test flags on the client thread before queued `server.execute` lambdas run. Copy values into final locals before `server.execute`. Values synced from the server reach the client 1 tick later, so wait a few ticks before reading them (or the HUD text) on the client.
- A player-moved vehicle has zero server-side motion (`getDeltaMovement`, and position minus old position, is 0 at the time a payload is handled). Use the speed the pilot reports.
- 26.3 has no `options.hideGui`: use `mc.gui.hud.toggle()` / `isHidden()`.
- Fabric `LivingEntityRenderLayerRegistrationCallback` adds a 3D layer to every humanoid renderer. After `model.head.translateAndRotate(pose)`, units are blocks, y points down, and the face is at -z.
- A living entity used as a camera (`mc.setCameraEntity`) looks where its HEAD points (`setYHeadRot`), not its `yRot`; an armor stand with only `snapTo` faces south.
- Worn armour counts (`getArmorValue`) only from the entity's next tick.
- Picture code that hides the HUD every tick must stop before the tick that restores it, or the HUD stays hidden and the jet HUD text freezes.
- Client-thread checks of server counters at "tick X" are races under load: count in game time on the server (`roundsWhileCooling`), and make sure the pilot sits in the NEW jet before judging it.
Other test changes: test 16 now counts 9 recipes (the jet recipe); `selftest/run.sh` waits 250. T-G2a takes the first shot time as last shot minus (shots - 1) x cooldown, because the client can see two shots land between two of its ticks.
Screens read this phase (final pictures from run 6 in `war/screens/phase3-*.png`; the run-3 ones were removed):
- jet_front, jet_side, jet_top, jet_rear_ab (afterburner flames), jet_banking: the jet looks right, missiles and bomb visible. jet_front has a Slow Falling swirl left over from T-J6's eject (test now clears effects; not re-shot).
- jet_gear: low side view, wheels and struts down, 4 missiles, the olive bomb with its yellow band. jet_armed: three-quarter view, same load.
- jet_cockpit: from above, the pilot's white helmet in the cockpit.
- jet_missile: a missile leaves the left wing on smoke and flame; the HUD shows 3 of 4 pips.
- jet_bomb_falling: from behind, the bomb just under the engines, partly behind the game's dismount hint (test now hides the HUD for this shot; not re-shot).
- jet_bomb_blast: from a still camera 22 blocks away: fire, smoke and debris on the runway where the bomb landed.
- jet_bomb_countdown: orange "BOMB 70s" with the bomb icon, 4 missile pips.
- pilot_front: white helmet, gold visor, olive mask with a steel valve, cheek fittings, corrugated hose down to a chest connector, harness straps: clearly an oxygen mask. pilot_side: the cheek fitting, visor edge and the mask cup sticking out; the hose partly hidden by the zombie's raised arm.
- pilot_player: the player in the full set (third person, front). pilot_jet_front / pilot_jet_side: the seated pilot through the canopy, helmet, visor and mask visible; the hose is mostly below the cockpit rim.
- `war/screens/phase3-offline-*.png`: renders made outside the game; mask, valve, straps, fittings and hose clearly recognisable.

## Phase 4 (the big tank): DONE, staged 13 Oct 02:46 (installs when Ethan's game closes) (13 Oct 2026, builder Claude Opus 5.5)
Test-run gate changed by the manager on 13 Oct, 02:15: Ethan's game not running, `memory_pressure` free at least 30 %, `kern.memorystatus_vm_pressure_level` 1 OR 2 (warn is fine; 4 = wait). Level 1 never came back that night (Chrome, Claude.app and a Virtualization helper hold it at 2). All 3 full runs ran at level 2, 36-44 % free.
Full runs on the final mod code (the staged jar has the same content as the one runs 1-3 tested):
- Run 1 (02:19): 112 PASS, 4 FAIL. Every T-B check passed. FAIL: 42 (golems 0 of 5), T-G1/T-G2a/T-G2b (gun rate spans 95/208/73 for 87/198/66). These are test races, now fixed (below).
- Run 2 (02:29): 115 PASS, 1 FAIL: T-J12 (armour 0 -> 0, a test race, now fixed). 42, T-G1, T-G2a, T-G2b all PASS exactly.
- Run 3 (02:36): 114 PASS, 2 FAIL: T-G7 and T-J10a, both test races, fixed after the run and NOT re-run (the limit was 3 full runs). T-J12 and 42 PASS.
Test races fixed this phase (the selftest only; no mod code changed for them):
- 42 (golems): the player is killed for test 37 at t=612 and respawns about 20 client ticks later. A slow respawn meant the golem was hit while the player was dead, and `Village` drops a dead player's provoke. The hit now waits until the player is alive. The judge looks every tick for up to 23 ticks, because golems are turned only every 10 server ticks.
- T-G1/T-G2a/T-G2b: the key's fire packets reached the server more than `TRIGGER_GRACE` (2 ticks) apart under load and stretched the rate. The test now also calls `Weapons.handleFire` every server tick (`holdOnServer`, a Fabric END_SERVER_TICK hook in the selftest).
- T-B2b/T-B2c: the trigger is held on the server the same way. The use key and F are proven by T-B2a and the earlier quick runs.
- T-J12: the armour is read 2 server ticks after wearing, in game time (the tick-1 and tick-3 jobs ran in the same server tick).
- T-G7: the HUD picture waited for `f == 7`, but a busy client saw the count jump from 6 to 8 (no hud_ak.png, text ""). It now uses `f >= 7`.
- T-J10a: the bomb left at 0.22 a tick, because the client was still flying T-J9's parked jet when the test set the speed. The test now waits for the pilot to sit in the new jet 50 up.
Facts for later phases:
- `BigTank`: HP shown 3000 = health 1000 x `HP_SCALE` 3 (Minecraft caps max health at 1024; every hit counts a third). Climbs 9. Box 6 x 4.6. Model 12 long (barrel to -11).
- Cannon: power 16 + 3 extra blasts of 7 out to 7 blocks, cooldown 36. F: salvo of 4 rockets, cooldown 60. Bullets do nothing (sparks at the hit). Blasts x0.25.
- Riders are shielded: the ALLOW_DAMAGE rule in `WarMachines` (`BigTank.shields`) stops all damage from outside to anyone inside. `WarMachines.shieldedInBigTank` counts these hits.
- 5 seats. The player is always seat 0 and the driver (vanilla `addPassenger` puts a Player first when the first passenger is not a player). A 6th is refused. `BigTank.crewFire(LivingEntity, Vec3)` gives the window point for a soldier's gun (phase 5). AI hook: the same autopilot hook as `Machine`.
- The cabin is fixed to the hull; only the turret and gun turn. A client hook stops the rider from targeting his own tank.
- Crater self-exit: the extra blasts' force runs through the fresh hole and digs under the rim up to about 24 blocks from the impact. `Tank.beforeShellBlast`/`afterShell` (and `Shooting.beforeShellBlast`, set only during the tank's own shell) let `BigTank.settleCrater` note the ground first. Afterwards, the ground over every freshly dug cell caves in and the walls slump to steps of 3. The box is 32 columns each way, 18 down. Air that was there before is never touched. Cost: 11-13 ms once per big shell (perf label `bigtank-crater`). The small tank is unchanged (its hooks are empty).
- Kit: the big tank is the LAST item, so in a nearly full bag the older items keep their place.
- The mesh is 24,286 triangles, pre-built on a background thread at start (first-draw hitch 78 ms -> 5.4 ms). Perf in run 3: server 0.016/0.070 ms, client 0.014/0.092 ms, drawing 0.014/0.092 ms.
- The recipe has 9 items: 4 tanks + 3 iron blocks + 2 glass. Test 16 counts 10 recipes.
- The testworld player can be saved in Mask of Doom mode (green sparkles, health 24-28). The big tank tests turn doom off first.
- Quick debug mode: `BCTEST_ONLY=bigtank selftest/run-bg.sh` runs only the big tank stages (never count it as a full run). `selftest/run.sh` waits 400 x 3 s.
- Shift is the dismount key: a test that leaves Shift held makes the player get off at once.
Pictures (final run 3) are in `war/screens/phase4-*.png`, all read:
- Outside: front34, side, top, rear34 and front show camouflage, 217, flags, skirts, road wheels, tracks, the turret, the long gun with a muzzle brake, rocket pods and an aerial.
- treads: the links and wheels. glass: two crew inside, seen through the side windows.
- firing: muzzle flash and tracer. crater: a large stepped crater. climb: the tank on the 9 wall.
- Driver's seat: driver (windscreen, 3 lit screens), console, cabin (4 seated crew, a 14-shell rack, grated floor, light strips), window.

## Phase 5 (soldiers and sides): DONE, staged (installs when Ethan's game closes) (13 Oct 2026, builder Claude Opus 5.5)
Staged 13 Oct 04:51 (jar 9e19e907; `cmp` staged = built). Test runs at the end of this section.
### The soldier API (for phases 6-11)
- `Soldier.spawn(ServerLevel level, Vec3 pos, Soldier.Kind kind, BlockPos home)`: a soldier at pos guarding home, uniform seeded by the position (overall about 60 camo / 40 black; riflemen 30 % black, gunners 65 %, officers 40 %, pilots never). `Soldier.spawn(level, pos, kind, home, variant)` picks the uniform: `Soldier.CAMO`, `Soldier.BLACK`, or -1 for the seeded mix. Returns null if the entity could not be made. `setup(kind, variant, face)` re-dresses one (6 faces).
- Kinds: `RIFLEMAN` (AK, combat helmet), `GUNNER` (machine gun, cap), `PISTOLEER` (officer: pistol, beret), `PILOT` (flight suit, white helmet and mask, pistol).
- Orders: `setMode(Soldier.Mode.GUARD | ADVANCE | RETREAT | HOLD)`, `setHome(BlockPos)`, `advance(Vec3 target)` (= set target + ADVANCE), `setHoldYaw(float)` (HOLD faces it, e.g. a parade row). GUARD stays within 12 of home and fights within 45; ADVANCE marches to the target (path every 20 ticks, asked again after 10 ticks standing when a path ends early), stops to fire within 40, then marches on; RETREAT goes home and fights only when hit; HOLD stands and still fights. Read back with `mode()`, `home()`, `advanceTarget()`, `target()`, `kind()`, `variant()`.
- Saved in the world: kind, variant, face, mode, hold yaw, home, advance target (`SoldierKind` ... `SoldierTargetX/Y/Z`).
- Fights only while `War.active()` (`War.setActive(true/false)`; phase 11's buttons) and only the CITY side (`Side.of`: villagers and iron golems now, later anything `implements Side.Sided` with `team() == CITY`). Never MILITARY or NONE (zombies are not its business).
- Counters for tests: `shotCount`, `reloadCount`, `reloadDoneCount` per soldier; `Soldier.totalShots`, `Soldier.maxRaysInATick`.
- `/warspawn soldier <rifleman|gunner|pistoleer|pilot> [n]` (gamemaster level): n soldiers in a row in front of the player, guarding there.
### Sides (`Side.java`)
- `Side.Team { MILITARY, CITY, NONE }`, `Side.Sided` (implement `team()`), `Side.of(e)`, `Side.friendly(a, b)`, `Side.enemies(a, b)`. Players, soldiers and every `Machine` are MILITARY. Villagers and iron golems are CITY. Phase 6's defenders, cannons and catapults: implement `Side.Sided` returning CITY.
- Bullets fly through friends (`Shooting.passesThrough`): a soldier's rounds pass through everything MILITARY; the player's rounds pass through his soldiers (he can still shoot his own empty vehicles). Blasts never hurt the owner's side (`Shooting.NoSelfHarm`, R18).
### Soldiers in a big tank (crewFire)
- A soldier boards with `soldier.startRiding(bigTank)` (seats 1-4; the player is always seat 0, a 6th rider is refused). Seated, it never moves and fires at the nearest CITY unit within 50 blocks (`Soldier.SEAT_RANGE`).
- Each shot asks `BigTank.crewFire(soldier, targetPoint)`: the point just outside its own side window, or null when the target is behind the hull or on the other side (then it does not fire this tick). The sight check uses the same window point. Phase 9's vehicles can copy this: give the vehicle a `crewFire(LivingEntity, Vec3)` and add it to the `seated` test in `Soldier.think`/`tryFire`.
### Balance levers (master spec: levers change only here)
- `ModItems.SOLDIER_DAMAGE` 0.7 (x the player's gun damage) and `SOLDIER_EXTRA_SPREAD` 1.5 degrees (as phase 1 left them).
- NEW `ModItems.SOLDIER_VS_GOLEM` 0.15: a soldier's round does x0.15 to an iron golem. Why: T-S2 says 10 soldiers firing at a 500 HP armour-12 golem for 60 s kill nothing. Without the lever they did 37.5 HP a second (dead in 13 s); with it about 5 HP a second (about 300 in 60 s, measured in every run). Zombies are unchanged (6 hits of 3.5). Change it here if golems should die faster in the real war (phase 11).
- `Soldier.RANGE` 96: a soldier's round flies at most 96 blocks (they fight within 50).
- The burst and pause numbers are in `Soldier.tryFire`: rifle bursts 3-5, gunner 10-20 then 20 ticks off, pistol one shot every 15 ticks; aim error about 0.035 x distance per burst.
### Cost (R33)
- Server: the soldier's own work is timed as `PerfStats.SERVER "soldier"`; client: `PerfStats.CLIENT "soldier"` (ticks) and `"soldier-render"` (pose and draw state). Target search every 10 ticks staggered by id, path every 20, at most 1 ray a tick (a sight check or a shot).
- Two costs were cut this phase: soldier shots no longer put a light block at the muzzle (a lighting update per shot; the player's guns still do), and a soldier's tracer is drawn for its first 48 blocks only (a long miss sent a particle packet every 8 blocks). Before: 10 soldiers 1.33 ms a tick average with 220-290 ms spikes; after: 0.07-0.09 ms average, worst 0.4-1.9 ms.
- The first shots of a session load code once (a 200-300 ms hitch on the server at the war's first second, seen in 2 debug runs before the cuts). The test's cost book starts after the war's first second; the hitch itself was not measured again after the cuts.
- Client warm-up: `SoldierRenderer.warmUp()` builds the gear and gun meshes (7,004 triangles) and runs every pose once at start (20 ms), so the first soldier on screen costs no more than the rest.
### The look (how it is made)
- Body: the player model in a 64x64 skin painted by `tools/gen_soldiers.py` (camo or black, 6 faces). Gear in 3D by `CombatGearLayer` + `SoldierMesh` (helmet shell, net, band, strobe, side rails, chin strap, vest pouches, radio and aerial, straps, belt). The helmet is a superellipsoid shell (exponent 5) so the square head's corners never poke through.
- Guns in 3D by `SoldierGunLayer` + `GunMesh` (AK, machine gun with 6 turning barrels and a blur shell at speed, pistol), placed by `SoldierPose` (aim, carry, reload, recoil; arms reach the grips). The soldier's pistol is drawn x1.6 (`GunMesh.SOLDIER_PISTOL_SCALE`), because 4-pixel fists hide a true-size one.
- The machine gun's barrels are drawn turning at 1.15 radians a tick (about 3.7 turns a second), not the real 20: faster turning strobes on screen and looks slower or backwards.
- The player's own guns are 3D too (`GunItemRenderer`, item model type `warmachines:gun`). First person: the 3D gun alone, held low on the right, barrels spinning and flash while firing. Arms are NOT drawn: 26.3 draws no arm with a held item, and arms drawn from the shoulders pass by the eye and fill the picture (switch `GunItemRenderer.DRAW_ARMS`).
### Pose fix round (13 Oct, after the manager's look at the pictures)
- Before: the AK arms were one straight 12-px box each (straight out, "sleepwalker"), the AK was drawn at the player's 0.82 scale (tiny), the machine gunner's fists sat beside the gun at the belly with the handles too thin to see, and there was no strap.
- Arms: `SoldierModel` now draws each held arm in two pieces (upper arm 6 px from the skin's top rows, forearm 7 px from its bottom rows, one row overlap), a two-bone reach (upper 4.5 px, forearm 4.8 px to the fist's centre; vanilla's fist is about 9 px from the shoulder pivot) bent toward a pole per arm (`SoldierRenderState.poleR/poleL`: down and out for the AK and pistol; for the machine gun the right elbow goes back, the left out and forward). Out of reach the arm points straight and the forearm stretches at most 1.2x. The free left arm (walking) is the vanilla one. `SoldierModel.lastElbowR/L` hold the last elbow angles.
- AK: `GunMesh.SOLDIER_AK_XY` 1.15 (thickness and height) and `SOLDIER_AK_Z` 1.0 (length); the player's own AK keeps `AK_SCALE` 0.82. Aim: stance -60, butt at (3.5, 0.8, -1.0) px in the left shoulder pocket, left fist on the pistol grip (gun space 0.075 back, 0.075 down), right fist under the handguard (0.24 forward), head pitch 10 and roll 14. Elbows (offline check of the same maths): right 84, left 101 degrees.
- Machine gun: `GunMesh.SOLDIER_MG_SCALE` 1.2 (was the player's 0.9). In `mgBody` the carry handle is a bar 0.28 long, radius 0.03, on two posts, and the front T handle moved back to `MG_FRONT_HANDLE_Z` -0.165 on a post on the rotor housing, bar 0.34 wide. Hold: stance 60, gun origin (top of the carry handle) at (-2.5, 8.8, -2.0) px (axis at the hip), fists 1 px above each handle so the bar runs through the fist's lower half. Elbows: right 93, left 141. Sling (`SoldierGunLayer.sling`, 3 web-strap boxes per gunner): front handle post, up over the left shoulder, down the back to the right hip.
- Pictures re-shot in 3 soldier-only runs (iteration 1: new arms and AK, the gunner's fists sat at the chest above the gun; 2: fists lifted onto the handles but forearms still across the chest; 3: longer arm bones, gun hung at the hip, right elbow back, left arm reaching down onto the T handle) and the full run below. Every T-S check passed in all 3.
- Full run 4 (fix round, jar content identical to the staged jar, unzip + diff): 131 PASS, 1 FAIL: T-G5a (V with 14/30 starts the reload: the check looked 4 client ticks after the press and the server had not read it yet; T-G5b in the same run counted the reload as started and then cancelled, so the reload did start, a few ticks late). Test race, fixed in the selftest (waits up to 30 more ticks for the server); not re-run (one full run was the limit). Perf: server 10 soldiers avg 0.070 ms, worst 0.355 ms; client pose and draw avg 0.056 ms, worst 0.358 ms.
### Selftest
- Quick debug run of only the soldier checks: `BCTEST_ONLY=soldiers selftest/run-bg.sh` (about 5 min; never count it as a full run). `selftest/run.sh` now waits up to 600 x 3 s (the soldier stage adds about 6 min).
- Soldier stages `soldierTests` 0-3 (arena 60 blocks north of the vehicle arena): T-S1a/b/c, T-S3a/b, T-S2a/b, T-S4, T-S5, perf (server, client, rays), then 28 pictures (`soldier_*.png`, `player_*_fp.png`, `player_*_third.png`) and T-S6 spin checks.
- Test races fixed this phase: test 2 (the saved player can join in mid-air and fall from y 91 to 56; the zombie was placed at the mid-air height and F hit air: the old tests now start once the player stands on the ground), T-G2a (a busy client was still inside the 70-tick reload when the server had finished it and fired again: the "extra round" check now asks the server whether the reload is done).
- Soldiers' rounds never break blocks: the player's pistol breaks the one block it hits, but a soldier's pistol miss did the same (with drops), digging the world in a long war and costing up to 4 ms on one shot (full run 3). `Soldier.tryFire` passes `max(0, blastPower)`.
- T-S8 (new): 2 soldiers boarded a big tank (`startRiding`), each fired 30 rounds in 300 ticks out of its own side window at a golem off that side (7.2 and 7.0 HP), stayed seated, and the tank took nothing.
### Phase 5 test runs (gate each time: his game closed, 40-45 % free, pressure level 2)
- Full run 1 (jar b99d3bcf): 130 PASS, 1 FAIL: test 2 (F hit air: the saved player joined in mid-air at y 91 and fell to 56; the zombie was put at 91). Test race, fixed (wait to land).
- Full run 2 (jar 571d9d9e, bigger soldier pistol): 129 PASS, 2 FAIL: T-G2a (the "extra round" race, fixed) and T-V3b (the small tank stuck in its own crater: `blocked=2`, no room on top of a 3-block step under an overhanging lip at x+25.5, 5 down; the crater's far rim was at x+27 instead of the usual 32. The crater shape is random; T-V3b passed in runs 1 and 3 in 4.0 s. Phase 2 code, not changed this phase. Fix for later: give the small tank the big tank's `settleCrater` (about 7 ms once per shell)).
- Full run 3 (jar 571d9d9e, final selftest): 130 PASS, 1 FAIL: T-S perf server, worst 4.083 ms: one soldier pistol shot of 3.99 ms (average shot 0.040 ms). The only extra work a pistol shot does is its block breaking (above); removed after the run (not proven to be that shot: the log does not say whether it hit a block). T-G7 and T-J10a (phase 4's two unrun fixes) PASS in all 3 runs; test 2 and T-G2a PASS.
- After run 3 the only mod change is that one line in `Soldier.tryFire`. Proven by a soldier-only run on the final jar 9e19e907: every T-S check PASS, T-S8 PASS, server 0.090 ms average, worst 0.951 ms. The old tests were not run again on that jar (3 full runs was the limit); no soldier exists in any older test.

