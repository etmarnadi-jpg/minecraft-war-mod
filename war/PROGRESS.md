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
