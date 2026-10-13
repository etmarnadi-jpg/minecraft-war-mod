# PHASE 11: the war itself: launch, AI for every machine, the radio, victory, final tests and install

READ FIRST: 1. war/SPEC-00-MASTER.md (R12, R13, R18, R21, finish line F1..F6) 2. this file 3. PICK-UP.md 4. war/PROGRESS.md 5. Side.java, entity/* (every unit class), WarBuild.java and the `warwar.sites` file (phase 10) 6. selftest/ (how the scripted war test will run)

## War state (War.java)
- `War.active()`, states PEACE, WAR. Start: `War.launch(server)`; stop: `War.callOff(server)`. Chat broadcast on each: "WAR! The army is moving out." / "Call off. The army returns to base." Every tick budget: scan every 10 ticks, never all units in one tick.
- Triggers (R12): the red and blue buttons in the base command centre (UseBlockCallback on the stored positions, plays a siren sound over the base, redstone-lamp like flash), the item `command_radio` (right-click toggles launch/call-off, shift+right-click calls 6 reinforcement soldiers beside the player, cooldown 60 s, limit 36 soldiers alive), `/war launch|stop|status`. The radio is in the kit and in the creative tab, with a recipe.
- `/war status` and the status sign: "WAR" or "PEACE", military units alive by kind, city fighters alive by kind. War ends itself with a message when (a) VICTORY: no defenders/knights/golems/cannons/catapults left within 250 blocks of the city centre; or (b) DEFEAT: no military unit alive and the player dead. After the end: state PEACE; the surviving armies stand down (military returns to base, city units go back to posts). Optionally `/war reset` rebuilds nothing (the city rebuild is `/warbuild city`).
- Survives a restart as PEACE (units keep their saved modes; on load if the game says WAR is not active all go GUARD/post).

## Military AI
Vehicles with NO player rider and `War.active()` and `mode != PLAYER_PARKED` run an autopilot. If a player boards, the AI stops for that vehicle; when the player leaves it returns to AUTOPILOT only if war is still on.
1. Tank (AI): drives toward the city's south gate in a straight line, using the climb assist to cross anything; stops at 55 blocks from the nearest CITY unit/wall and fires at the nearest CITY target it sees (cannons first, then golems, then the wall in front of it at the gate), shells with the usual cooldown, rockets when a target is a Machine-like group; when the wall in front is closed it fires at the wall until a breach (gate or wall) exists, then moves in through it or climbs over, whichever is shorter; keeps 20+ blocks from other tanks; stuck detection (no progress 4 s -> back up 8 blocks and turn 30 deg). Never drives into water deeper than 1; routes around lakes with 15-degree turns.
2. Big tank (AI): same as the tank but leads, 9 climb, drives straight at the south gate, its 4 crew soldiers ride inside. On launch the manager spawns/assigns 4 soldiers (RIFLEMAN x2, GUNNER x2) into its seats if the player is not in seat 0 (and if the player is, the crew still boards seats 1..4). They fire from the windows (`crewFire`). When the big tank dies the crew is ejected and fights on foot.
3. Jet (AI): scramble: spawn on the runway threshold if the jet is parked (start the roll with the throttle at 1.0 and lift off at speed 1.0), climb to 70 blocks above the city, then repeat strafing runs: approach the city from the base side at 45 blocks altitude with a 10 deg dive, fire cannons at the nearest CITY unit in sight within 160 blocks, pull up at 25 blocks above ground or after 40 rounds, turn in a smooth 180/270 degree loop, run again. Keep clear of terrain (look ahead 12 blocks in the flight path; if blocked, climb). Avoid flying into other jets. All smooth, using the same flight model as the player jet (the AI feeds the controls: desired heading/pitch/throttle). Jets do not land during a war; on call-off they return, line up with the runway, land. If they cannot, they circle at 60 blocks until Ethan lands them or they run out of time (5 minutes), then crash-safe despawn with a small effect.
4. Soldiers: ADVANCE toward the south gate, fighting; the gunners/riflemen spread out in a line 30 blocks wide, stop 40 blocks from the wall to fire, press on after vehicles breach. Tower nest gunners (12) at the base stay in GUARD and fire at jets/enemies within 45 only if the city attacks the base.
5. Reinforcements: radio only. Dead units are not respawned automatically.
6. The player is free: may fly a jet, drive a tank, ride the big tank, or fight on foot; the AI never takes the player's vehicle.

## ADDITIONS (12 Oct)
- Helicopters: on launch the 10 gunships SCRAMBLE together (staggered 1 s apart), transit to 80 blocks from the city, then ORBIT the city at 35 blocks altitude (radius 40, each at a different phase and altitude 30..45) while their door gunners fire; every 3rd heli sends its 2 paratroopers via DROP over the keep / flag at 70 blocks up; helis keep 15 blocks away from ballistae when they can (they stay out of 110 blocks when HP below 40%, then RETURN, land, and do not come back). The Captain only moves when the player calls it (phase 9 radio orders); in ATTACK_CITY it does figure-eights at 35 blocks.
- Paratroops that land go ADVANCE toward the flag; 2 squads take the flag (phase 9 Flag).
- Troop trucks carry soldiers to 45 blocks from the gate; jeeps escort tanks; medics follow the main line; snipers stay on their high posts and shift to the closest high ground within 80 of the wall in ADVANCE; engineers follow tanks and repair.
- Howitzers fire on their own in war (phase 8 numbers); trebuchets answer.
- Militia waves run in war (phase 8). Archers, ballistae, clerics are on their own AI.
- War end: VICTORY by defeating the defenders OR capturing the flag; DEFEAT as before. The end screen, medals, scoreboard, siren, fanfare are from phase 9.

## FAIRNESS TEST (R29), required before the end
Three AI-only wars (no player in the world; use a dummy invulnerable observer), 12 minutes max each, different `Random` seeds for target choice. Log per minute the counts alive on both sides and the winner. Accept if: neither side wins in under 6 minutes, the military wins 1 or 2 of the 3, and no side loses more than 90% in the first 3 minutes. If not, tune the levers listed in SPEC-00 FAIRNESS (at most 2 tuning rounds, each round re-runs all 3), record each change and the reason in PROGRESS.md. If it still fails after 2 rounds, report the true numbers in plain words and stop tuning.

## City AI (all in war; phases 6, 8 and 9 provided the units)
On launch: swordsmen and knights stay at the walls and gates until a MILITARY unit is within 80 blocks, then rush; golems rush at 150; cannons and catapults fire as per their ranges; the city also reacts if the military hits it in peace? No: no war, no shooting. If the player shoots a CITY unit in peace, only golems get angry (kept).

## Persistence of units' modes
After launch, mark units with a state int in their NBT; load as GUARD after restart.

## Final checks (selftest scripted war; run in a throwaway copy of the real built world)
T-F1 Launch via the button (click the stored position through the test player), via the radio, via `/war launch`: each sets WAR, sends the chat message, flips the sign. Stop likewise. Peace again after each.
T-F2 A 5-minute scripted war (6000 ticks, accelerated if the harness allows) in the REAL built city/base: at least 1 city fighter dies; at least 1 military unit is within 60 blocks of the city wall; at least 1 tank has crossed the ditch and either the wall or a breach; at least 1 jet made 2 strafing passes (log pass count and rounds); 0 exceptions in the log; "Can't keep up" never longer than 2 s; heap does not grow past 80% of max.
T-F3 Big tank with 4 crew rides from the base to the city south gate without getting stuck for more than 10 s.
T-F4 The war can be called off mid-battle and everyone goes back; jets land or circle as described.
T-F5 Victory is detectable: `/warspawn`-clear all CITY fighters (kill via command in the test) and the message VICTORY appears; the state is PEACE.
T-F6 (partly replaced by the FAIRNESS TEST) Balance numbers measured and written down in the report: time for the big tank + 4 tanks + 24 soldiers + 10 jets to breach the south gate and reduce the city to under half its fighters; target 4..10 minutes of real time. If it takes under 2 minutes or over 20, adjust a number in PROGRESS.md (with the reason) and rerun once.
T-F7 SCREENSHOTS of the war: wide shot of tanks at the wall, a jet strafing, golems charging, the big tank firing, cannon fire from the walls. READ them; describe.
T-F8 All earlier tests pass (47 old + the new).
T-F9 `./build.sh --install` done with the game closed; mods folder holds exactly one `bedrockcontrols-*.jar` plus the five other mods; a backup of the previous jar exists; `warbuild` marker not left behind; game launched via `launch.py "Claude world"` once and `[war]` lines and no exceptions in `latest.log`, then closed.

## Hand-over
Write `war/FINAL-REPORT.md` with only three things in plain words: the result, what Ethan should do (open "java", walk to the red button in the command centre, press it; fly the jet with W/S/mouse; ride the big tank), and what is not working or not proven (at least: nothing was hand-played by Claude; list every test that is flaky). Then PICK-UP.md gets a new top section "War mod". Build the designed PDF for Ethan's Desktop with `~/vpp-latest/tools/pdf-build.py` from the md (rule 3) and verify the file exists.

## After this phase (not part of it)
One bug hunt by Astra (read-only), one fix round for the closed list, then FREEZE.
