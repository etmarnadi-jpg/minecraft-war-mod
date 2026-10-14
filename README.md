> Folder renamed 12 Oct 2026 to minecraft-java-mods. Newest notes and lessons: PICK-UP.md

# Minecraft Java: Bedrock controls + "java" launcher (11 Oct 2026)

Controls (mod `bedrockcontrols-1.0.0.jar`, in the game's mods folder; options.txt: attack = F, drop = Q):
- Hold Shift: raises the shield (off hand first). Releasing Shift lowers it. Shift still sneaks.
- F: hits. With Shift held, the shield stays up through the hit, so it is still up after it.
- With blocks in the main hand, Shift only sneaks (so bridging works).
- Holding F on a block (mining) lowers the shield so mining works.
- R stays "use/place". Backup of old keys: options.txt.before-bedrockcontrols.

Rebuild: `./build.sh` then copy the jar to `~/Library/Application Support/minecraft/mods/`.
Test: `selftest/run.sh` (set ARGV to a launch json) runs a scripted check in a throwaway world copy.
Result 11 Oct: 6 of 6 passed (shield up on Shift, hit while shielding, shield still up, lowers on release,
F alone hits, blocks in hand = sneak only).

Launcher: `~/Applications/Java.app` (Cmd+Space, "java") runs `launch/launch.py`: opens the game directly, no
launcher window. If the game is already open it does nothing (no second copy). Login token is read from the
official launcher's launcher_accounts.json; if it is old, singleplayer still works, but servers/Realms need
the official Minecraft launcher opened once to refresh the login.

## War machines (v2.0.0, 11 Oct 2026)
Needs Fabric API (installed in mods/). Items are in the Combat creative tab.
- **Pistol, AK, Machine Gun**: hold the use key (right mouse) with the gun in your main hand. Instant-hit, every shot makes an explosion where it lands (never hurts you). Uses Bullets (creative mode is free). Machine Gun is the fastest and fires 2 bullets per ammo.
- **Tank**: place it, right-click to get in, Shift to get out (right-click + Shift on an empty tank picks it up). W/S drive, A/D turn, mouse aims the turret, hold the use key to fire a Tank Shell (big explosion, 6 power). Crushes mobs, very high health.
- **Car**: place it, right-click to get in (2 seats). About 33-36 blocks/second (sprinting is 5.6). A/D steer. Rams mobs.
- Recipes: shapeless, see `tools/gen_assets.py` (bullet = gunpowder + iron, pistol, AK, machine gun, tank, car, tank shell). Tweak numbers in `ModItems.java` (guns), `Tank.java`, `Car.java`.
- Build: `./build.sh --install`. Test: `selftest/build.sh` then `ARGV=<argv json> selftest/run.sh` (16 checks, flat arena in a throwaway copy of the world; screenshots land in testrun/screenshots).

- 11 Oct later: infinite ammo (no Bullets/Shells needed); kit (pistol, AK, machine gun, tank, car) topped up on every join and every respawn, `/warkit` gives it on demand; no fall damage for players and vehicles; tank speed 0.37 (was 0.28).

## Latest changes (11 Oct, evening)
- No upward kick when firing. Shot animals keep their food/leather/XP drops.
- Explosions (gun rounds, tank shells, rocket) break blocks and ALL materials drop (no drop decay): `Shooting.blast`.
- Rocket launcher (infinite ammo, in the kit, crafting recipe): `Shooting.rocket`, huge blast plus 6 extra blasts, tears through even stone/obsidian.
- Car/tank: Space or Shift gets you out. Hit a vehicle twice within 3 s (fist/sword, not bullets) and it packs into your inventory.
- Launcher takes an optional world name: `launch.py "Claude world"`.

## Mask of Doom, new gun looks, long range (11-12 Oct)
- **Mask of Doom** (in the kit, `/warkit`, Combat tab, craftable): hold it and press the use key (R) = doom on; again = off. Doom gives black-purple doom armour (the skin), 200 health, flight, and heals. Dying ends it (no armour dropped). It survives switching items and quitting the world.
- Flight: hold Space = rise to a fixed 14 blocks above the ground below you and hover (follows the terrain); Shift+Space = dive, explosion and the green earthquake ring (`Shockwaves`) that breaks anything not tougher than 6 hardness and knocks mobs over.
- F in doom: tap = 3 green balls (2 hands + centre), double tap = one giant green ball (huge blast + quake), hold = 10 second beam (then let go of F to use it again). Mining/hitting with F is off while doom is on.
- All of it is `Doom.java` (server), `DoomClient.java` (keys, flight), `Projectiles.java` (flying missiles and balls), `Shockwaves.java`.
- Rocket launcher fires a real missile (flies up to ~1200 blocks, trail of fire) from the hand to the crosshair spot.
- AK / machine gun: movie muzzle fire (flame cone, orange glare, sparks, a real light at the barrel for a moment, orange tracers), damage 40 / 30; pistol 28 damage, no spread, breaks exactly the one block it hits. Bullet range 600 blocks (tank shell 600).
- Self test: every run starts on a flat stone platform in the sky (the saved game's position used to make tests 2, 5, 23 flaky).

## 12 Oct 2026 later: village, rescue, quieter guns (full detail in PICK-UP.md)
- `Village.java` builds a big flat village with golems on join when `warvillage.once` exists; golems all hunt anyone who hits one; `Village.rescue` puts you back if you fall through the floor.
- Guns toned down (machine gun flash 1, light 6, fewer sparks). Doom paused. Always close the game before swapping the jar.

## WAR phase 1, 12 Oct 2026: balanced guns, magazines, reload, ammo on screen, no rocket launcher
(Numbers come from `war/SPEC-00-MASTER.md`; this replaces the older gun numbers above.)
- **Infinite spare ammo, reload needed.** Every gun has a magazine. Hold R (use key) to fire. When the magazine runs empty the gun reloads by itself, even while you keep holding R, and starts firing again on its own when the reload ends. **V** reloads a part-empty magazine (key "Reload gun", category "War Machines" in Controls). Switching to another item cancels the reload. Joining and respawning fill every magazine.
- Ammo on screen, bottom right above the hotbar line: "AK 23/45"; orange "RELOADING" while reloading; red when empty.
- Pistol: damage 8 (4 hearts; 6 before 13 Oct), 6 ticks between shots, magazine 17 (was 12), reload 30 ticks (1.5 s), no spread, breaks exactly the one block it hits, range 200.
- AK: damage 8 (was 5), 3 ticks, magazine 45 (was 30), reload 45 ticks, spread 1.2 degrees, breaks nothing, range 300.
- Machine gun: damage 6 (was 4), 2 ticks, magazine 200 (was 100), reload 70 ticks, spread 2.4 degrees, breaks nothing, range 300.
- Bullets never explode: where one lands there is a small spark, a puff and a hit sound. Muzzle fire, tracers and the muzzle light are unchanged. The tank cannon still explodes.
- The rocket launcher is gone for the player: not in the kit, not in the creative tab, no recipe, and any rocket launcher in your bag or ender chest is taken away on join, on respawn and on `/warkit`. The item stays registered so old worlds load. The rocket itself (`Projectiles.Kind.ROCKET`) is kept for the tanks (phase 2).
- Code: `Weapons.java` (magazines, reload, ammo display), `Shooting.shoot` takes any `LivingEntity` shooter (soldiers and jets later), `ReloadPayload` / `AmmoPayload`, HUD in `client/WarMachinesClient.java` (Fabric HUD API, `HudElementRegistry`).
