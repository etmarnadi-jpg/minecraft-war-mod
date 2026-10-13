# PHASE 6: the villagers' fighters and old-age weapons, buffed golems

READ FIRST: 1. war/SPEC-00-MASTER.md (R15, R16, R17, R18, numbers) 2. this file 3. PICK-UP.md 4. war/PROGRESS.md 5. Side.java, entity/Soldier.java (phase 5), Shooting.java, Projectiles.java, Village.java 6. `javap` of net.minecraft.world.entity.monster.illager.Vindicator and net.minecraft.world.entity.animal.golem.IronGolem (goals, attributes)

## VillageDefender (entity/VillageDefender.java, id `warmachines:defender`), extends PathfinderMob implements Sided (CITY)
- Two ranks in a synced byte: SWORDSMAN and KNIGHT. Table numbers: swordsman HP 80, armour 8, melee 12, speed 0.3, knockback resistance 0.6; knight HP 160, armour 15, melee 18, speed 0.27, knockback resistance 0.9. Persistent. Drops 0 items (XP 5).
- Look: humanoid, own skins (swordsman: blue-white tabard over chainmail, iron sword in hand, round helmet; knight: full plate, plume, kite shield on the off hand, iron/diamond sword shown). `textures/entity/defender_sword.png`, `defender_knight.png` (64x64, gen_assets.py). Held items are the vanilla iron sword (knight: diamond sword; offhand shield).
- Goals: `MeleeAttackGoal` (fast: 20 ticks between swings), `MoveTowardsTargetGoal`, wander near `post` (home) 15 blocks in peace, patrol the wall-walk waypoints when the builder gives a patrol path, `NearestAttackableTargetGoal` for Sided MILITARY entities (players too) ONLY while `War.active()`. In war they leave their post and rush any MILITARY unit that comes within 80 blocks of the city centre, and fight at the gate. Knights guard the keep and rush last.
- Shield: knight blocks bullets from the front (damage x0.3 when the attacker is within 90 deg of its front). Swordsmen x1.
- They can hurt vehicles: damage x0.5 to Machines (so a swarm of 20 swordsmen hurts a tank). Sword hits knock players back lightly.
- They respect `Village.provoke`? No: only golems do. Defenders act on war.

## Iron golem buff
- Existing golems anywhere in loaded chunks get attributes on spawn/join/chunk load (`ServerEntityEvents.ENTITY_LOAD`): MAX_HEALTH 500 (heal to full when first buffed), ATTACK_DAMAGE 40, ARMOR 12, KNOCKBACK_RESISTANCE 1.0, MOVEMENT_SPEED 0.33, FOLLOW_RANGE 64. Mark them with a scoreboard tag `warbuffed` so it is applied once. Persistent.
- In war, golems within 150 blocks of the city centre get a target goal for MILITARY units; they path to the gate. The previous `provoke` rule stays for peace.
- They hit vehicles at x0.5 (tank) and x0.3 (big tank).

## Cannon (entity/VillageCannon.java, id `warmachines:village_cannon`), CITY, not a Mob that walks: a `Mob` with no goals, immobile, invulnerable to bullets, HP 120 (explosions hurt it x1, so tanks can kill it)
- Model (ModelPart ok): black iron barrel 3 blocks long on a wooden carriage with two wooden wheels, turns toward the target (yaw) and elevates (pitch). Texture `cannon.png`.
- AI, only in war, every 5 ticks: pick the nearest visible MILITARY target within 90 blocks (vehicles and soldiers and the player; jets within 70: flak). Aim with a lead. Fire after reload 80 ticks: a cannonball: fast projectile (use `Projectiles` kind CANNONBALL, speed 3.0, slight arc not needed), direct damage 30, blast power 3 (vanilla block resistance, not soft), big black smoke puff and flame at the muzzle, sound `GENERIC_EXPLODE` pitch 0.9 volume 2. Flak: against a jet within 70 blocks: burst at the jet's position with probability 1/3 per shot, 15 damage.
- Recoil: model nudges back for 8 ticks.
- Can be placed by the builder with `VillageCannon.spawn(level, pos, yaw)`. Also an item `cannon` (VehicleItem-like) for Ethan to place; military-placed cannons are MILITARY (item-placed cannons belong to the placer's team = MILITARY; the builder's are CITY): synced team byte.

## Catapult (entity/VillageCatapult.java, id `warmachines:village_catapult`), same family
- Model: wooden frame on 4 wheels, a swinging arm with a bucket holding a boulder; animation: arm cocks back over 40 ticks (reload), snaps forward on fire.
- AI: war only; target a MILITARY unit between 25 and 130 blocks; ballistic arc: compute launch velocity for the distance (speed 2.2, 45 deg), the boulder is a `Projectiles` kind BOULDER flying a real parabola, blast power 6 where it lands, direct damage 40, radius splash damage 15 within 4 blocks, reload 140 ticks. Smash block particles on release.
- HP 150.

## Projectiles additions
Kinds CANNONBALL (straight, with gravity 0.01), BOULDER (parabolic, gravity 0.05), owner may be a non-player (generalise `Projectiles.P.owner` to `Entity`/`LivingEntity` and make `detonate` use `mobAttack` damage sources). Teams: friendly-fire off by `NoSelfHarm`.

## Commands
`/warspawn defender <swordsman|knight> [n]`, `/warspawn cannon`, `/warspawn catapult`, `/warspawn golem [n]` (buffed) for testing.

## Checks
T-C1 Swordsman vs player (no armour, 20 HP): in war the player dies in 2..4 hits; in peace nothing. Knight: 2..3 hits.
T-C2 One swordsman vs a tank: tank loses a measurable amount (log) but not more than 40 HP in 10 s.
T-C3 Cannon at 80 blocks hits a stationary tank, or lands within 3 blocks, in 5 shots; reload gap 80 ticks respected; peace: no shots in 600 ticks.
T-C4 Catapult lands a boulder within 6 blocks of a stationary target at 100 blocks in 3 shots; crater visible.
T-C5 Golem buff: after loading, `/data get` (or entity attribute log) says HP 500, attack 40, armour 12. A golem attacks a soldier in war and not in peace.
T-C6 Flak: a jet-like target (the Jet if phase 3 is in; it is) circling at 40 blocks altitude gets hit sometimes, never more than 1 in 3 per shot.
T-C7 SCREENSHOTS: swordsman, knight, cannon firing, catapult mid-throw, golem. READ them; describe.
T-C8 Earlier tests pass.

## Done = checks pass, installed, report written.
