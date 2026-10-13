# MAP: where things are (Minecraft Java mods; started war phase 4, 12 Oct 2026)

Read PICK-UP.md first; this file only says where to look.

## Build, test, install
- `./build.sh`: runs `tools/gen_assets.py` (textures, icons, lang, recipes) then javac of all `src/`, makes `bedrockcontrols-2.0.0.jar`. `--stage` copies it to `staged/` (the watcher `war/install-when-closed.sh` installs it when Ethan's game closes). `--install` only when his game is closed.
- Classpath (build.sh line 8): `M/versions/26.3/26.3.jar` + `deps/modules/*.jar` + every jar in `M/libraries`. Look up a Minecraft API with `javap -cp "$M/versions/26.3/26.3.jar" <class>` (add `-p` for private members).
- Selftest: `(cd selftest && ./build.sh)`, then `selftest/run-bg.sh`. Results: `[BCTEST] PASS/FAIL` lines; log `testrun/logs/latest.log`; pictures `testrun/screenshots/`. Waits up to 400 x 3 s.
- Quick debug run of only the big tank checks: `BCTEST_ONLY=bigtank selftest/run-bg.sh` (not the full suite; never count it as one).
- Quick debug run of only the soldier checks: `BCTEST_ONLY=soldiers selftest/run-bg.sh` (about 5 min; not the full suite). Only the city checks: `BCTEST_ONLY=city selftest/run-bg.sh` (about 10 min). The full suite takes about 30 min; `selftest/run.sh` waits up to 600 x 3 s and retries up to 3 times (to stop a run, kill run-bg, mac-heavy, caffeinate, run.sh and the game).
- Only the helicopter checks: `BCTEST_ONLY=heli timeout 1500 selftest/run-bg.sh` (about 13 min; dispatched at stage `CLIMB.length + 8`, DONE at `+ 9`). `selftest/run.sh` now waits up to 900 x 3 s (phase 7 made the full suite about 40 min).
- `~/bin/mac-heavy` (wraps the test game) stops the job if swap grows fast (13 Oct: "swap +1096 MB, ran 60s"); start it again once the gate passes.
- Pictures: copy `testrun/screenshots/` out after each run (it is wiped). F1 (`hideHud`) also hides the first-person hand and held item, so first-person gun pictures keep the HUD.
- Shooting details: `Shooting.shell` = main blast at the impact + extra blasts up to `extraRadius` out and 2 lower (their force runs through the fresh hole, so craters can be undercut 20+ blocks from the impact); vanilla `ServerExplosion` rays lose 0.225 per 0.3 block in air.
- Test gate (manager, 13 Oct): Ethan's game not running (`pgrep -f "FabricMcEmu.*Application Support/minecraft"` empty), `memory_pressure` free >= 30 %, `sysctl -n kern.memorystatus_vm_pressure_level` 1 or 2 (4 = wait).

## Mod code (`src/ethan/warmachines/`)
- `WarMachines.java`: registration, kit (`giveKit`), creative tab, ALLOW_DAMAGE rules (golem anger, big tank keeps riders safe), commands.
- `ModItems.java`, `ModEntities.java`: items and entity types (sizes, tracking range).
- `Shooting.java`: bullets (`shoot`), tank shells (`shell`), counters for tests, `SHOOTING` flag and `lastHitAt` while a bullet hurts something.
- `Projectiles.java`, `entity/Ordnance.java`: rockets, missiles, bombs.
- `PerfStats.java`: per-system tick cost (`[perf]` lines once a minute; `avgMs`, `maxMs`, `flush` for tests).
- `entity/Machine.java`: every vehicle (seats, driving, climbing, autopilot hook). `entity/Tank.java`: cannon + F rockets, with hooks the big tank overrides (`muzzleAt`, `shellFrom`, `cannonExtraRadius`, `muzzleEffects`, `onCannonFired`, `rocketFrom`, `beforeShellBlast`/`afterShell` around its own shell; `Shooting.beforeShellBlast` is set only during that call). `entity/BigTank.java`: the big tank (seats, bullet-proof, shields riders, `crewFire`, `seatMesh`, `settleCrater`: its crater's undercut rim caves in and the walls slump to steps of 3 so it can drive out). `Machine.climbAssist`/`obstacleAhead`: the climb logic (`climbBlocked` 1 = no room to rise, 2 = no room on top). `entity/FighterJet.java`, `entity/Car.java`.
- Client (`client/`): `WarMachinesClient.java` (keys, renderer registration), `JetMesh.java` (mesh builder `B`: quad/tri/loft/tube/box; `Part` = 8 floats per vertex), `JetRenderer.java` (`draw`, `drawColoured`), `BigTankMesh.java` + `BigTankRenderer.java` (the big tank's model), `MachineModel/MachineRenderer` (small tank, car).
- Soldiers (phase 5): `entity/Soldier.java` (spawn, orders, targets, firing; `think` is the server AI), `Side.java` (MILITARY/CITY/NONE), `War.java` (peace/war switch). Client: `SoldierRenderer` (+ `warmUp`), `SoldierModel` (two-piece bent arms, two-bone reach with a pole per arm), `SoldierPose` (aim/carry/reload/recoil, hand targets, poles), `SoldierGunLayer` (3D guns, spin, flash, machine-gun sling), `CombatGearLayer` + `SoldierMesh` (helmet, vest, radio...), `GunMesh` (AK, MG, pistol meshes; `SOLDIER_AK_XY/Z`, `SOLDIER_MG_SCALE`, `SOLDIER_PISTOL_SCALE` are the soldiers' sizes, the player's guns keep `AK_SCALE`/`MG_SCALE`), `GunItemRenderer` (the player's guns in 3D, first and third person), `Kit` (texture atlas patches). Skins and gear textures: `tools/gen_soldiers.py`. `/warspawn soldier <kind> [n]` in `WarMachines`.
- City side (phase 6): `entity/VillageDefender` (swordsman, knight), `Golems.java` (buff + war targets), `entity/SiegeEngine` + `VillageCannon` + `VillageCatapult`, `item/SiegeItem`, `War.setCity`. Client: `DefenderRenderer` + `DefenderGearLayer` + `DefenderMesh` (helmets, shield, swords), `SiegeRenderer` + `SiegeMesh` (cannon, catapult, balls), `CityKit` (atlas `city_kit.png`). Skins and atlas: `tools/gen_city.py`. Cannonball and boulder: `Projectiles.launchBall`, drawn by `OrdnanceRenderer`.
- Helicopters (phase 7): `entity/Helicopter` (flight, seats, door guns, AI pilot modes, the Captain, crash), `entity/Parachute`, `Soldier.Kind.PILOT/PARATROOPER`, `HeliControlPayload`. Client: `HeliMesh` + `HeliRenderer`, `ParachuteMesh` + `ParachuteRenderer`, the flight helmet's rounded shell in `JetMesh.gearHead` (the pilot helmet's armour texture leaves the head empty). Paint: `tools/gen_heli.py`. `/warspawn helicopter|gunship`, `/warcaptain [follow|attack|return]`.
- Mesh space for the jet and big tank: +x right, +y up, -z front, y 0 = ground. Renderer turns by `180 - yaw`.
- Textures are painted by Python: `tools/gen_assets.py` (all), `tools/gen_bigtank.py` (big tank 512 texture; its UV layout is in the BigTankMesh comments).

## Minecraft facts looked up with javap (26.3)
- `Entity.startRiding(Entity)` = `startRiding(e, false, true)`; the second argument forces the ride past `canRide` (vanilla's `boardingCooldown`, 60 ticks after any `stopRiding`). On the server it ALWAYS refuses a vehicle whose EntityType cannot be serialized: never put `.noSave()` on a rideable type (override `shouldBeSaved()` instead).
- `TicketType.ENDER_PEARL`: timeout 40 ticks, flags 14 (loading, simulation, keep dimension active); `PORTAL` 300 ticks with persist; `FORCED` never expires. `ServerLevel.isPositionEntityTicking(BlockPos)` says if an entity there would tick. Seen in phase 7: the Captain flew into a chunk that was not entity-ticking yet and stopped ticking for good (alive, not removed, tickets expired); holding still until the chunk ahead ticks fixed it.
- `MinecraftServer.getAverageTickTimeNanos()`; `Entity.needsSync` (public, no `hurtMarked` in 26.3); `Entity.shouldBeSaved()`.

## Selftest (`selftest/src/ethan/bctest/mixin/TestMixin.java`)
- One tick hook; old tests by tick number `n` (they start once the player stands on the ground), then `gunTests`, then `vehicleTests` stages: climb trials, crater, rockets, damage, jet (`jetTests`), big tank (`bigTankTests`, stages 0..8), soldiers (`soldierTests` 0..3, `seatTest` T-S8, `sBuildPics` the 28 pictures), city (`cityTests` 0..8, `cBuildPics` the 14 city pictures), helicopters (`heliTests` 0..8, `hBuildPics`), DONE.
- `logNearCamera(mc, name)` logs every entity within 64 blocks of the camera for a picture (find what is in a shot).
- Helpers: `gp`, `lane`, `dropVehicle`, `spawnVehicle`, `bigAt`, `crewman`, `aim`, `shot`, `hideHud`.
- `holdOnServer(consumer)` runs code at the end of every server tick (Fabric END_SERVER_TICK); `serverHold = null` stops it. Use it for held-trigger timing checks: a key held on a busy client reaches the server late.
- A stage's final check often runs in `server.execute(...)` right before `hNext`/`cNext`: copy the client flags into finals first (hNext resets them before the server runs the lambda; phase 7 lost two results that way).
- The other way round: a value the server stores in `server.execute` at one client tick is not there yet a few client ticks later when the server is busy. Start it at -1 on the client and wait for it (T-J4 failed once in phase 7's full run 5 reading the old 0).
- `./build.sh` makes a jar with a new hash every build (zip times), even with no change: to prove two jars are the same build, unzip both and `diff -rq`.
- Under load the client and server tick apart: judge in server game time, wait for state (alive, seated in the NEW vehicle) instead of fixed tick numbers, and use `>=` for counters the client may see jump.

## Records
- `war/SPEC-*.md` specs, `war/PROGRESS.md` facts for later phases, `war/PHASE-N-REPORT.md` results, `war/screens/` pictures.
