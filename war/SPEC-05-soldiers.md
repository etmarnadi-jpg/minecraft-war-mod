# PHASE 5: my soldiers, and the sides system (who fights whom)

READ FIRST: 1. war/SPEC-00-MASTER.md (R10, R18, numbers) 2. this file 3. PICK-UP.md 4. war/PROGRESS.md 5. Shooting.java, Weapons.java (phase 1 made `shoot` take any LivingEntity and added the Ammo table) 6. entity/Machine.java 7. `javap` of net.minecraft.client.model.HumanoidModel / renderer classes in the 26.3 jar for how an entity draws a humanoid with a held item

## Sides (ethan/warmachines/Side.java)
`enum Team { MILITARY, CITY, NONE }`, `interface Sided { Team team(); }`, static `Side.of(Entity)`: Players, Soldier, Machine (all vehicles, jets, tanks, big tank), military-placed cannon: MILITARY. Villager, VillageDefender, IronGolem, VillageCannon, VillageCatapult: CITY. Everything else NONE.
`War.active()` (static boolean; set by phase 11; default false). Rules:
- Peace: no unit of either side picks a target on the other side. Exception kept from before: hitting an iron golem makes golems hunt that player for 2 minutes (`Village.provoke`, only for golems; it also works on the new city's golems).
- War: units of each side may target any entity of the other side (players included). The player is on the MILITARY side.
- A unit never damages its own side (cannon blasts and tank blasts must not hurt MILITARY when fired by MILITARY, nor CITY by CITY): add the team check inside `Shooting.NoSelfHarm.shouldDamageEntity` (`Side.of(owner) == Side.of(entity)` -> false, only when owner's side is not NONE).
- Vanilla mobs are untouched by the sides (zombies still hate the player).

## Soldier (entity/Soldier.java, id `warmachines:soldier`, extends PathfinderMob, implements Sided)
1. Three kinds in a synced byte: RIFLEMAN (AK), GUNNER (machine gun), PISTOLEER (pistol). HP 40, armour 6, speed 0.28, knockback resistance 0.3, persistent, does not despawn, no drops except XP 0.
2. Looks: humanoid (player-like model, `HumanoidModel`), own skin `textures/entity/soldier_{rifle,gunner,pistol}.png` (64x64 camo: green/olive combat gear, helmet, vest; gunner has heavier vest and bandolier; pistoleer officer cap). Holds the matching gun item in the main hand (visible). Muzzle flash on the shot (reuse `Shooting` flash). Name tag none.
3. Guns: the same table as the player's with damage x0.7 and spread +1.5 deg, the same magazine and reload (their own `Ammo` in the entity), infinite spare ammo. They really reload (stand still 30..70 ticks). Burst behaviour: rifleman fires in bursts of 3..5, gunner in bursts of 10..20 with pauses of 20, pistoleer single shots every 15. They aim with a small lead and error so not every shot hits.
4. Modes (synced int, set by the war manager, base builder and the radio): GUARD (default), ADVANCE (move toward `advanceTarget`, engage), RETREAT (go home, no fighting unless hit), HOLD.
   - GUARD: stay within 12 blocks of `home`, face outward, wander slowly; in WAR shoot enemies within 45 blocks that it can see.
   - ADVANCE: pathfind toward `advanceTarget` (NavigationUtil; allow breaking nothing), stop to fire at any visible CITY unit within 40 blocks, walk again after each burst. Never stand still more than 3 s without a target.
   - Soldiers inside a vehicle seat (BigTank): do not move, fire at the nearest visible CITY unit within 50 blocks from the window.
5. Target choice: nearest CITY unit it sees, preferring those within 15 blocks, then golems/defenders, then cannons; ignores Villagers (non-defender) unless they stand in the line of fire. Never targets MILITARY or NONE. Only in war.
6. Fall damage none, drowning normal, takes player-attack damage from CITY units, bullet damage from CITY (there are none) and explosions.
7. Spawn egg style: items `soldier_call` not needed. Provide `/warspawn soldier <kind> [n]` for testing and base building, and `Soldier.spawn(level, pos, kind, home)`.
8. Persistence of `home`, `mode`, kind via NBT (`addAdditionalSaveData`/`readAdditionalSaveData` in 26.3 may be `ValueOutput`/`ValueInput`: check the jar).
9. Performance: target search every 10 ticks, path recompute every 20, never more than 1 raycast per tick per soldier.

## Checks
T-S1 Spawn 3 kinds; each holds the right gun item; each fires and reloads (log counts: shots, reloads).
T-S2 Damage balance: in war, a rifleman kills a zombie (20 HP) in 4..8 hits; 10 soldiers firing at an iron golem for 60 s kill nothing (golem 500 HP, armour 12): measure and write the real number in the report.
T-S3 Peace: no soldier shoots a villager or golem placed 10 blocks away, 600 ticks. War: they shoot a placed golem and a placed defender-like `Villager` target dummy marked CITY (use an iron golem).
T-S4 Teams: a tank shell fired by the player does not hurt a Soldier standing at 3 blocks; a zombie stays hurt by it.
T-S5 ADVANCE: a soldier walks 120 blocks over flat ground to a target within 60 s.
T-S6 SCREENSHOT: the three kinds side by side, front and side, one firing with flash. READ them; describe in the report.
T-S7 Old and earlier-phase tests pass.

## Done = checks pass, installed, report written.
