# PHASE 1: guns balanced, magazine and reload, ammo on screen, rocket launcher removed from the player

READ FIRST: 1. war/SPEC-00-MASTER.md (numbers table) 2. this file 3. PICK-UP.md 4. src/ethan/warmachines/{ModItems,Weapons,Shooting,WarMachines}.java, item/{GunItem,RocketLauncherItem}.java, client/WarMachinesClient.java 5. selftest/src/ethan/bctest/mixin/TestMixin.java (how tests press keys)

## Do
1. Numbers: set pistol, AK and machine gun to the table in SPEC-00 ("Numbers"). Add fields `magazine`, `reloadTicks` to `GunItem`.
2. `Shooting.shoot`: bullets no longer call `blast` (blastPower 0 for AK and MG). Impact = small spark/puff particle and a bullet hit sound, no block damage, no explosion. Pistol keeps "breaks exactly one block" (negative blastPower path) and nothing else. Keep the muzzle flash, tracer and light as they are (toned down on 12 Oct).
3. Generalise the shooter: change `Shooting.shoot(ServerPlayer ...)` to take a `LivingEntity shooter` (players and later soldiers, jets). Keep a ServerPlayer overload so nothing else breaks. `damageSources().playerAttack` becomes `mobAttack` for non-players. The `SHOOTING` flag stays.
4. Magazine and reload, server side in `Weapons`: per player and per gun item a `Ammo{int inMag; long reloadDoneAt}` map (UUID -> Map<Item, Ammo>). A shot uses 1 round (machine gun: 1 round per shot of its 2 pellets, as today the 2 shots per ammo). At 0 rounds the gun starts reload automatically even while the player keeps holding the use key R (no new press needed; firing resumes by itself when the reload ends); during reload it cannot fire (dry click sound once). After `reloadTicks` the magazine is full. Spare ammo is infinite. Switching away from the gun cancels the reload (check the held item every tick). Join/respawn: all magazines full.
5. Reload key: new Fabric key mapping "Reload" default `V` (category "War Machines"), client sends `ReloadPayload` (new, copy the pattern of FirePayload/ExitPayload and register it in WarMachines). Server starts a reload only if the held item is a gun and the magazine is not full.
6. Ammo on screen: send the ammo state to the client (`AmmoPayload` clientbound: item id, inMag, magazine, reloading flag). Client draws "AK 23/30" bottom-right above the hotbar, "RELOADING" in orange while reloading, red when empty. Use the Fabric HUD API (look in `deps/modules` for the hud/rendering module name) or the action bar if the HUD API is not usable; say which in the report.
7. Reload feel: play `ITEM_CROSSBOW_LOADING_MIDDLE` (or similar) at start and `ITEM_CROSSBOW_LOADING_END` at the end, small smoke from the gun. No animation needed.
8. Remove the rocket launcher from the player: remove from `giveKit`, `keep`, the creative tab, `res/data/.../recipe/rocket_launcher.json` and `gen_assets.py` recipe output, and add a join/respawn sweep that deletes any `ROCKET_LAUNCHER` stack from the player's inventory. KEEP the `Projectiles.Kind.ROCKET` code and the item class; tanks use the missile in Phase 2. The item stays registered (so old worlds do not crash) but is hidden and unobtainable.
9. Update `README.md` gun section and the lang file. Keep infinite ammo wording: "infinite spare ammo, reload needed".

## Checks (selftest, add to TestMixin; each prints PASS/FAIL)
T-G1 AK held, fire 30 rounds: rounds 31 does not fire, reload starts by itself, after 45 ticks mag is 30 and it fires again.
T-G2 Machine gun 100 rounds then reload 70 ticks. Pistol 12 then 30 ticks.
T-G3 Damage: a zombie (20 HP) takes at least 4 AK hits and at most 6 (no spread), a pistol needs at least 4. No block is broken by 30 AK shots at a stone wall (count blocks before and after).
T-G4 Pistol breaks exactly 1 block.
T-G5 V key during a half-empty magazine starts the reload; swapping the item cancels it.
T-G6 After join and after respawn no rocket launcher is in the inventory; `/give` is not needed to prove it, check the inventory after `/warkit`.
T-G7 The HUD text shows (screenshot of the selftest, Read it and describe in the report).
All old tests that depended on bullet explosions (rocket hole 23 is about the rocket; leave it retired or adapt) are listed in PROGRESS.md as retired or adapted.

## Done = checks pass, `./build.sh --install` done with the game closed, report written.
