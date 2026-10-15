# WAR MOD: MASTER SPEC (written 12 Oct 2026, from Ethan's message of 12 Oct)

READ FIRST (in order, every builder, every phase):
1. `~/builds/minecraft-java-mods/war/SPEC-00-MASTER.md` (this file)
2. `~/builds/minecraft-java-mods/war/SPEC-0N-*.md` for your phase (N in the prompt)
3. `~/builds/minecraft-java-mods/PICK-UP.md` (lessons learned, how to build, close the game, test)
4. `~/builds/minecraft-java-mods/src/ethan/warmachines/WarMachines.java` and `Shooting.java` and `entity/Machine.java`
5. `~/builds/minecraft-java-mods/war/PROGRESS.md` (what earlier phases finished and any changed numbers)
6. `~/TRUTH.md` (models, machines; this build uses no AI model or voice, so only the machine facts matter)

Ethan's words, kept whole so nothing is lost:
"there should be a war, I should have my military with fighter jets, tanks, and one big battle tank, and these vehicles should be able to go over walls that are higher than two blocks, and the fighter jets should be genuine fighter jets, they aren't all finicky and blocky and moving in a block way, it should be natural and fluid and have guns, and also the guns do too much damage so find some balance, and the tanks should cause a bigger explosion and should be able to get out of its own explosion hole, and so it's my military base, that I can choose when I choose to launch war against the villagers, now the villagers also have defenders with swords, and old age weapons, like cannons and catapults, and the villagers' own defenders should be very strong, and also buff the iron golems, and basically it's the villagers' entire city, so make an entire city for villagers, and a military base for me, with everything I asked for, and I can go inside the big tank, the daddy tank which is the biggest one and has an interior, and a see-through glass that is bullet proof, and there are multiple soldiers that I have with the AKs and machine guns and pistols, and the RPG should be removed because it causes too much damage and should only be on the tanks, and also make a reload with infinite ammo for the guns."

## Finish line (written before the build; done means ALL of these)
F1. Every numbered requirement R1..R31 below passes its check (listed in each phase spec).
F2. `selftest` full run: all old tests (47) still pass or are retired on purpose in PROGRESS.md, plus every new test listed in the phase specs. Two failing tests that were already flaky before (34 quake, 23 rocket hole) may stay flaky; the Mask of Doom is PAUSED and is not touched.
F3. The built world check: a city and a base exist in "Claude world", logged `[war] DONE`, `/warcheck` prints counts that match section "Numbers".
F4. A scripted war runs 5 minutes with no exception in the log and no "Can't keep up" longer than 2 s; at least one defender dies and at least one military unit reaches the city wall.
F5. Screenshots of the jet (4 angles), the big tank inside and outside, a soldier, a defender, a cannon, a catapult, the city from the air and the base from the air were taken by the selftest and LOOKED AT by the builder (Read the PNG), and the jet looks like a jet (see R6).
F6. Ethan's one real try: he opens "java", lands in the base, presses LAUNCH WAR, and sees the war. Claude cannot play it by hand (computer use sees a black screen), so this one step is Ethan's. Everything before it is proven by log, world files and screenshots.
After F1..F6: ONE bug hunt (Astra, `codex exec`, read-only, per memory "Astra does bug hunts"), ONE fix round, then FREEZE (USAGE-RULES 7, 8).

## Requirements
R1  Guns are balanced: no gun kills in one or two hits; no explosion from ordinary bullets.
R2  Guns have a magazine, a reload (key V, and it reloads BY ITSELF the moment the magazine runs empty while the use key R is held, no extra press) and infinite spare ammo. Ammo shows on screen.
R3  The rocket launcher is gone from the kit, the creative tab, the recipes, and from any bag that has one. Rockets exist only on tanks (small tanks and the big tank), on the F key.
R4  Tanks fire a much bigger explosion, and can drive out of the hole it makes.
R5  Tanks, the big tank and the car climb walls of any height up to their limit (tank 7, big tank 9, car 3 blocks) instead of stopping at 1 block.
R6  The fighter jet looks and flies like a real fighter jet: smooth lofted shape (no cube stacks), swept wings, canopy, twin tail, nozzles with afterburner glow, landing gear that retracts; flight is fluid (banks into turns, pitches smoothly, throttle, no snapping of angles, no blocky stepping).
R7  The jet has a machine gun (twin cannons, tracers, balanced damage), air missiles on F, and ONE bomb on Space that reloads every 75 seconds (Ethan, 12 Oct, replaces the earlier no-bombs-no-missiles rule). The RPG stays tanks-only (that is the hand-held launcher; the jet's missiles are the jet's own weapon).
R8  The big tank ("Daddy tank") is the biggest vehicle: a player can ride inside it, there is a real interior (floor, seats, console, walls with an inside face), windows of see-through glass, and bullets cannot hurt the tank's glass or the people inside.
R9  The big tank carries the player (driver and gunner) plus 4 soldiers who shoot from inside.
R10 Soldiers (mine): three kinds (rifleman AK, gunner machine gun, pistoleer), real guns with the same magazine and reload, balanced damage, they stand guard in peace and march and fight in war.
R11 The military base has: runway, 5 hangars holding 10 jets, tank yard with 4 tanks, a big hangar with the big tank, barracks, armory, control tower, command center with a red LAUNCH WAR button and a blue CALL OFF button, parade ground with soldiers, a wall.
R12 The player chooses when war starts: red button, the Command Radio item (right-click), or `/war launch`. War stops with the blue button, the radio (right-click again) or `/war stop`.
R13 My military fights on its own in war: tanks and big tank drive to the city and fire, jets strafe, soldiers march and shoot.
R14 The villagers' city is an entire city: wall with towers and gates, streets, houses, market, church, forge, farms, barracks, a castle keep.
R15 Villager defenders with swords are very strong (swordsmen HP 80, knights HP 160 and armoured).
R16 The city has old-age weapons: cannons (on walls and towers) and catapults (in the courtyards). They fire on their own in war.
R17 Iron golems are buffed (HP 500, attack 40, armour 12) and the city has at least 20.
R18 In war the city side (defenders, golems, cannons, catapults) fights the military side (the player, soldiers, all war machines). In peace nobody on either side attacks the other (golems still anger if the player hits one).
R19 No unit in the war can destroy the world's performance: server stays at 20 TPS for normal play, heavy loops are spread over ticks.
R20 The old village built on 12 Oct is left alone (not deleted, not part of the war).
R21 A victory or defeat message appears in chat; `/war status` shows both sides' counts.
R23 10 helicopter gunships at the base, each with 4 door machine guns manned by soldiers who really fire; plus 1 flyable helicopter in the player's kit.
R24 The Captain helicopter: 5 machine guns, 4 for soldiers and ONE FOR ETHAN that no soldier ever takes. He can call it with the radio.
R25 Helicopters look and fly like real helicopters (smooth mesh, spinning rotors, fluid flight), same quality bar as the jet.
R26 Paratroopers drop from the helicopters with parachutes, land, and fight.
R27 Each helicopter carries paratroopers (2 each) and the Captain too.
R35 Big tank walk-in (SPEC-04B ADDED 13 Oct): he walks around inside, safe and healing, AI crew fires from stations, vehicle bay lets small tanks drive out. R28 More of my units: medic, sniper (also a player sniper rifle), engineer, Humvees of two kinds (gun Humvee with a rotating machine gun the gunner aims by the rear handles, and a troop Humvee with a canvas open back and 2+2 seated against the side walls; several of each, SPEC-08 ADDED), troop truck, field artillery (4 howitzers).
R29 The city is FAIR: archers, ballistae (anti-air), trebuchets (counter to artillery), clerics (healers), militia waves, cannon flak. Scripted AI-only wars must not be a stomp for either side (see FAIRNESS).
R30 Artillery strikes by radio, a radar screen (HUD) and map screen if workable, smoke grenades and flares that matter to the AI, a siren and war sounds, capture the flag on the castle, medals and a scoreboard.
R31 The Command Radio item has four modes: launch/call off, artillery strike, call the Captain, reinforce.
R34 Soldiers come in camo AND all-black uniforms; the AK is shouldered (stock on the shoulder, right hand on the front, left on the grip and trigger, sling across the body); the machine gun is a long 3D rotating six-barrel cylinder held with both hands on top handles and a shoulder strap, spinning and firing (SPEC-05 ADDED section).
R32 Everything that is mine looks like real military: soldiers in camouflage uniforms with combat helmets, tactical vests, boots and gloves (3D armour pieces plus a detailed skin), pilots in flight suits with helmets, vehicles in military paint with markings, all judged by screenshots.
R33 It runs smoothly on Ethan's Mac (Apple M4, 16 GB, fanless): about 60 FPS average and 20 TPS during the full war, using the machine's cores and memory well (SPEC-12). Every phase logs its tick cost and stays inside the budgets.
R22 The Mask of Doom is not touched. The old tests still build.

## Numbers (change one only in PROGRESS.md with the reason)
Guns (damage = half-hearts, 2 = 1 heart; player 20 HP):
- Pistol: damage 8, 6 ticks between shots, magazine 17, reload 30 ticks, spread 0, breaks exactly one block (keeps the old behaviour), range 200.
- AK: damage 8, 3 ticks, magazine 45, reload 45 ticks, spread 1.2 deg, no block damage, range 300.
- Machine gun: damage 6, 2 ticks, magazine 200, reload 70 ticks, spread 2.4 deg, no block damage, range 300.
- Sniper rifle (SPEC-08): damage 20 (x2 in the top fifth of the target), 40 ticks, magazine 8, reload 60 ticks, spread 0, range 400.
- (13 Oct 2026, Ethan: the guns were nerfed too hard. Raised from pistol 6/12, AK 5/30, machine gun 4/100, sniper rifle 14/5 (damage/magazine). Soldiers kept as they were by lowering their factor from x0.7 to x0.45. The pintle guns (helicopter doors, Humvee roof ring) keep damage 4.)
- Bullets do not explode. They leave a small spark/puff at the impact and chip nothing (except the pistol's one block).
- Infinite spare ammo always. Reload cancelled by switching item.
- Soldier guns use the same table with damage x0.45 (x0.7 before 13 Oct) and spread +1.5 deg: a soldier's AK does 3.6, his machine gun 2.7, the sniper 9.
Vehicles:
- Car: HP 80, climbs 3 blocks, as it is now otherwise.
- Tank: HP 600, climbs 7, cannon: power 12 soft blast plus 2 extra blasts of 6 around it, direct damage 60, 24 ticks between shots; F = rocket salvo of 2: each direct damage 25, blast power 5, 50 ticks cooldown. Takes x0.2 from bullets, x0.5 from explosions, golem hits x0.5.
- Big tank: HP 3000, climbs 9, 6 wide x 4.6 tall x 12 long, seats 5 (driver/gunner + 4 soldiers), cannon: power 16 soft blast plus 3 extra blasts of 7, direct damage 100, 36 ticks; F = salvo of 4 rockets, 25 direct, power 5, 60 ticks cooldown. Bullets do 0 damage to it and to anyone inside. Explosions x0.25, golem x0.3.
- Jet: HP 250, hitbox 2.4 x 1.6, stall speed 0.7 blocks/tick, cruise 1.8, max 2.8, cannons: damage 4, 1 round/tick alternating wings, range 300, overheat after 60 rounds then 40 ticks cool (this is the jet's reload); missiles on F: 4 under the wings, one every 40 ticks, 15 s to reload all 4 after the last, direct 30, blast 4, guided toward the target under the crosshair within 150 blocks (turn 5 deg/tick), else straight; bomb on Space: one bomb, 75 s (1500 ticks) to reload, falls from the belly with the jet's speed, direct 80, blast 8, then three extra blasts of 4; takes bullets x1, explosions x1.
City side:
- Swordsman: HP 80, armour 8, sword damage 12, speed 0.3, knockback resistance 0.6. Knight: HP 160, armour 15, damage 18, speed 0.27, knockback 0.9.
- Golem (buffed): HP 500, attack 40, armour 12, knockback resistance 1.0, speed 0.33. Count in city: at least 20.
- Cannon: cannonball direct damage 30, blast power 3 (soft off, vanilla resistance), range 90, reload 80 ticks, shoots vehicles and soldiers and the player, flak burst at jets within 70 blocks (1 in 3 chance to hit, damage 15). Catapult: boulder arc, range 25..130, blast 6, direct 40, reload 140 ticks.
Counts built: city: 60 villagers, 40 swordsmen, 12 knights, 20+ golems, 12 cannons, 4 catapults, 30 archers, 16 ballistae, 2 trebuchets, 6 clerics, the castle flag. Base: 24 foot soldiers (10 rifle, 8 gunner, 6 pistol) plus 4 medics, 4 snipers, 3 engineers, 40 helicopter gunners and 20 paratroopers aboard 10 gunship helicopters, 2 jeeps, 2 troop trucks, 4 howitzers, 4 tanks, 1 big tank, 10 jets, the Captain helicopter (called by radio), 2 cars.

## Rules for every builder
- QUALITY BAR (Ethan, 12 Oct, after seeing the jet: "impressive work with the jet, keep it up at that quality"): the phase 3 jet is the standard for how everything that is drawn must look (smooth shapes, detail, military paint). The helicopter, the big tank and the soldiers must match or beat it. Open `war/screens/` jet screenshots first and compare your own to them.
- PERFORMANCE (R33): every new per-tick system logs its cost with PerfStats and stays inside the budgets of SPEC-12 (under 1 ms average each, scans every 10 or 20 ticks and staggered, meshes built once, particle and sound caps, nothing sent to players beyond 128 blocks). Read SPEC-12 "Rule for EVERY phase" before you write code.
- ETHAN PLAYS WHILE WE BUILD (rule from 12 Oct 18:50, replaces the old "close the game before swapping the jar"): never close or kill his real game; never write to the real mods folder while it runs; install through `./build.sh --stage` plus the `war/install-when-closed.sh` watcher; the selftest game is muted, in the background, -Xmx2G, and waits while memory is critical. Checks, tests and screenshots are never shortened: no dip in quality.
- Close the game before replacing the jar, never swap under a running game (PICK-UP.md). Test with the selftest, not by hand.
- Run Minecraft one at a time (`~/bin/mac-heavy`), screen on (`caffeinate -dims`, `~/bin/keep-awake-for-builds`), game never grabs mouse or keyboard.
- Spread any heavy loop over ticks (`Village.TASKS` pattern).
- Back up the jar and the world before the first install of each phase (backups/ folder).
- Compile with `./build.sh`, install with `./build.sh --install`. After every scripted edit recompile and diff.
- Do not write models, keys or machine facts anywhere except as TRUTH.md says. This build uses none.
- At the end write `war/PHASE-N-REPORT.md` (result, what Ethan should do, what is not working; three things only, plain words) and append facts later phases need to `war/PROGRESS.md`.
- Hard stop 200 steps per run; if not finished write `war/HANDOFF-N.md` and stop.

## Phases (one builder at a time, in order; the manager checks each before the next)
1. SPEC-01 guns: balance, magazine, reload key and auto-reload, HUD, rocket launcher off the player.
2. SPEC-02 vehicles: climbing, crater exit, bigger tank blast, tank rockets, bullet rules.
3. SPEC-03 fighter jet: mesh model, flight, guns, textures, screenshots.
4. SPEC-04 big tank with interior and soldiers' seats.
5. SPEC-05 soldiers (mine) and the sides system (who fights whom).
6. SPEC-06 city units: swordsmen, knights, cannons, catapults, golem buff.
7. SPEC-07 helicopters (10 gunships, Captain), paratroopers.
8. SPEC-08 more units: medic, sniper, engineer, jeep, truck, howitzer; city archers, ballistae, trebuchets, clerics, militia (fairness).
8B. SPEC-03B jet view fix (clear first-person view, wide FOV, small HUD) and SPEC-07B open helicopters (both sides open, no walls between guns, more space) plus more room and fewer limits in every vehicle (Ethan, 13 Oct).
8C. SPEC-04B walk-in big tank: much bigger, walk around inside (carried while it drives), AI crew firing from stations, safety and healing, rear ramp and vehicle bay so small tanks drive out (Ethan, 13 Oct).
9. SPEC-09 war feel: radio modes, artillery strike, radar, smoke and flares, siren and sounds, capture the flag, medals and scoreboard.
10. SPEC-10 builders: the city and the base (block placement), buttons, spawns, helipads, howitzer pits, ballista towers, flag.
11. SPEC-11 war manager: launch/stop, AI for every machine and unit, big tank and helicopter crews, paratroop drops, victory, FAIRNESS test, `/war`, scripted war test, install.
12. SPEC-12 performance: profile the full war on the Mac, fix the top costs, heap and JVM flags, worker threads, thermal test.
13. SPEC-13 cinematic gameplay trailer (Ethan, 14 Oct): runs after the Astra hunt, the fix round and the freeze; movie-theater style, fast, 100 to 130 s MP4 plus a 20 s teaser on the Desktop.
Then Astra hunt, one fix round, freeze, then phase 13 (trailer) on the frozen game.

## FAIRNESS (Ethan: "make it fair for the villagers")
The city is supposed to be able to win. Measured by the AI-only war test in SPEC-11 (no player involved, 3 runs with different random seeds): neither side may win in under 6 minutes; across the 3 runs the military wins at least 1 and at most 2; neither side loses more than 90% of its units in the first 3 minutes. Levers (in order): city militia wave size and timing, ballista accuracy and reload, trebuchet reload, cleric heal rate, cannon reload, artillery spread, helicopter HP, golem count. Change a lever only in PROGRESS.md with the reason; at most 2 tuning rounds, then report the real result honestly. With the player fighting, the military should be able to win in 6 to 15 minutes.

## Open risks (named so nobody is surprised)
- Minecraft 26.3 is new and unobfuscated: names may differ from older docs. Look in the jar (`javap`) before guessing.
- A real walkable interior inside a moving entity is not possible in Minecraft; the big tank's "inside" is the rider sitting in a modelled cabin with a console, seats, inner walls and glass. If Ethan wants to WALK around inside, that is a different design (a block structure), and he must say so.
- Jets at 2.8 blocks/tick load chunks fast; if the server stalls, lower max speed in PROGRESS.md and say so.
