# PHASE 8: more of my units (medic, sniper, engineer, jeep gun, troop truck, field artillery) and the city's fair counters (archers, ballistae, trebuchets, clerics, militia)

READ FIRST: 1. war/SPEC-00-MASTER.md (R28..R31, FAIRNESS section, numbers) 2. this file 3. PICK-UP.md 4. war/PROGRESS.md 5. Side.java, entity/{Soldier,Machine,Car,VillageDefender,VillageCannon,VillageCatapult}.java, Projectiles.java, Shooting.java

## My side

### Soldier kinds added to `Soldier` (same class, new kinds; skins `soldier_medic.png`, `soldier_sniper.png`, `soldier_engineer.png`, `soldier_pilot.png` already in phase 7; 64x64 via gen_assets.py)
- MEDIC: white helmet with red cross, medical bag; pistol (profile of pistoleer). Every 20 ticks finds the most wounded MILITARY unit (Soldier, player, even machines are NOT healed) within 25 blocks, walks to within 4 blocks (ignoring enemies unless shot at), heals 6 HP per 20 ticks with hearts particles and a small pop sound. Heals the player too (the player can also stand next to one). Does not attack unless attacked.
- SNIPER: ghillie look, long rifle in hand (new item `sniper_rifle` for the player too: damage 14, 40 ticks between shots, magazine 5, reload 60 ticks, spread 0, range 400, headshot (hit near the top 20% of the target) x2, tracer thin white, zoom: when the player holds the item and sneaks... Shift is shield in his mod: use the swap/`attack`? Skip the zoom). AI: takes position on a high block near its post (wall of base or a hill) and fires at the nearest visible CITY unit in 50..200 blocks; prefers cannons' crews and knights. Profile damage x0.7 for AI.
- ENGINEER: hard hat, tool belt, wrench; every 40 ticks: (a) repairs a damaged MILITARY Machine within 6 blocks by 30 HP (spark particles), (b) in ADVANCE, builds a sandbag wall (a row of 5 sandstone-slab-like blocks: use `smooth_sandstone_slab`/`brown_terracotta` 2 high, 5 wide) 6 blocks in front of itself facing the enemy, once per 60 s, max 6 walls alive (they decay after 5 minutes: removed in small steps). Carries a pistol.
All three: HP 40, same persistent rules, modes, NBT as Soldier.

### Jeep gun (entity/Jeep.java extends Car, id `warmachines:jeep`)
Open military jeep, mesh or good cube model (olive, spare tyre, windshield), 3 seats: driver, front passenger, rear gun seat with a pintle machine gun (use key fires when a player sits there, or a gunner Soldier fires automatically). Speed like the Car (top 0.8), HP 120, climbs 3. Item `jeep` (recipe, creative tab, kit gets one). AI: follows a leader tank/soldier group and carries 2 soldiers into war (driver is a hidden PILOT-kind soldier).

### Troop truck (entity/TroopTruck.java extends Machine, id `warmachines:troop_truck`)
Boxy olive truck with a canvas back, 10 seats (driver + passenger + 8 in the back). Speed 0.6, HP 200, climbs 3. AI (war): drives to 45 blocks from the south gate with 8 soldiers aboard, stops, unloads them (they go to ADVANCE). Item `troop_truck` (recipe, tab). 2 trucks at the base.

### Field artillery (entity/Howitzer.java, id `warmachines:howitzer`, MILITARY, immobile Mob, 4 at the base in pits behind the parade ground)
A long-barrelled gun on wheeled carriage (ModelPart ok, detailed). In war it shells the CITY: every 240 ticks per gun (staggered), target = a random CITY structure point or unit chosen from the city's defender positions within 140..420 blocks; shell flies a high parabola (kind `ARTY_SHELL`, speed 4.0, arc 60 deg, gravity), lands with spread 10 blocks around the target, direct 30, blast power 5 (soft false, vanilla resistance, so walls survive but get dented). Fairness: it cannot hit moving units well. The player can order a strike with the radio (phase 9) which asks the nearest Howitzer to fire a salvo. Placeable item `howitzer`.

## City side counters (fairness)

### Archers (VillageDefender rank ARCHER, 30 in the city on walls and towers)
HP 50, armour 4, bow (vanilla bow in hand), shoots arrows (real `Arrow` projectiles or the `Projectiles` kind ARROW_FAST) with damage 7, range 90, 20 ticks between shots, accuracy decent, targets any MILITARY entity including paratroopers in the air and helicopters within 90 (arrow damage to Machines x0.2, to Helicopters x0.4). Skin `defender_archer.png` (green hood).

### Ballista (entity/VillageBallista.java, id `warmachines:village_ballista`, CITY, immobile, 16 on towers and the wall-walk) — the anti-air
A giant crossbow on a swivel mount. Targets MILITARY helicopters, jets and ground machines within 110 blocks (flying targets first). Bolt: a fast big arrow (speed 5.0, lead-aimed), direct damage 45 to Helicopters, 30 to jets, 35 to ground Machines x0.5 vs tanks, reload 50 ticks, visible bolt trail. HP 80.

### Trebuchet (entity/VillageTrebuchet.java, id `warmachines:village_trebuchet`, CITY, 2 in the keep yard): the counter to my artillery
Tall wooden trebuchet, range 80..260, boulder parabola (BOULDER, speed 3.2), blast 7, direct 45, reload 220 ticks, targets Howitzers and tanks and big tank first. HP 200.

### Cleric (entity/VillageCleric.java, id `warmachines:village_cleric`, CITY, 6 in the city)
Robed priest with a staff (humanoid, purple-white robe). Heals CITY units (defenders, golems, cannons, ballistae) by 8 HP per 30 ticks within 20 blocks, hearts particles; also raises a golden shield glow (absorption 4 HP) once per fight. Follows the front line behind the knights. Unarmed, HP 40, flees from enemies within 8 blocks.

### Militia waves
While `War.active()` the city spawns a wave every 90 s (max 6 waves): 6 swordsmen + 4 archers + 1 knight, at the keep and the barracks, at most 60 city fighters alive in total from waves. They stop when the war ends. A wave is announced to the player in the status HUD ("City militia: wave 3").

### City cannons (phase 6) keep their numbers.

## Checks
T-M1 Medic heals a wounded soldier and the player within 5 s of reaching them; heals at most 6 HP per 20 ticks.
T-M2 Sniper: 5 shots kill a zombie at 180 blocks; a knight at 100 blocks loses 14 x armour per hit (log); player sniper rifle works with magazine and reload.
T-M3 Engineer repairs a tank 100 HP in 10 s and builds a sandbag wall that blocks bullets; walls decay.
T-M4 Jeep: 3 seats, rear gun fires with the player, soldier gunner fires; climbs 3 blocks. Truck: carries 8 soldiers 100 blocks, unloads them; both packable.
T-M5 Howitzer: 4 shells land within 12 blocks of the point, no shell kills a wall (stone brick survives power 5 mostly), not in peace.
T-M6 Archers hit a jeep at 60 blocks and a paratrooper in the air; ballista hits a heli hovering at 50 blocks within 4 shots and a jet circling at 70 within 10 shots (log hit counts, tune accuracy so it is a threat but not a certain kill).
T-M7 Trebuchet counter: a Howitzer at 220 blocks takes damage within 6 shots.
T-M8 Clerics heal, militia waves spawn on schedule and stop at war end; caps respected; TPS stays 20 with 60 extra fighters alive.
T-M9 SCREENSHOTS of each new unit (medic, sniper, engineer, jeep, truck, howitzer, archer, ballista, trebuchet, cleric). READ each, describe.
T-M10 Earlier tests pass.

## Done = checks pass, screenshots looked at, installed, report written.
