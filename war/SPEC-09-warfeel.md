# PHASE 9: war feel: artillery strikes by radio, radar, smoke and flares, siren and war sounds, capture the flag, medals and scoreboard, the Command Radio

READ FIRST: 1. war/SPEC-00-MASTER.md (R32..R35) 2. this file 3. PICK-UP.md 4. war/PROGRESS.md 5. Side.java, War (state; phase 11 will drive it, here make the API `War.launch/callOff/active`), entity/{Howitzer,Soldier,Helicopter}.java, client/WarMachinesClient.java

## Command Radio (item `command_radio`, kit, creative tab, recipe)
Modes (shown on screen above the hotbar, cycle with Shift + use key R... Shift is shield in his mod, so cycle with the V key while the radio is held, which is free because reload only works for guns), use key R runs the selected mode:
1. LAUNCH / CALL OFF (toggle war).
2. ARTILLERY STRIKE: the radio points at the crosshair spot (up to 600 blocks); the 4 Howitzers fire a 6-shell salvo landing in a 14 block spread around it after 8 s; a red smoke marker puffs at the spot at once; cooldown 45 s. Not in peace.
3. CALL CAPTAIN HELICOPTER (phase 7): calls it to the player; again = cycles its order FOLLOW / ATTACK_CITY / RETURN (chat line shows the order).
4. REINFORCE: 6 soldiers (2 rifle, 2 gunner, 1 medic, 1 sniper) appear at the nearest base gate and walk to the player, cooldown 60 s, limit 40 soldiers alive.
`/war launch|stop|status|artillery|captain|reinforce|score` do the same.

## Artillery strike detail
Dust-smoke column at the target (red), the sound of incoming shells whistling (`ENTITY_FIREWORK_ROCKET_LAUNCH` pitch 0.5 descending) 3 s before impact, ground shake effect on impact (screen push not needed), blasts as in phase 8 (power 5, 6 shells). Friendly units inside the area: NoSelfHarm covers military; the player is safe from MILITARY artillery by the side rule.

## Radar (client HUD + command centre screen)
1. HUD radar: a round 120-pixel scope in the top-left corner, toggled with key `K` ("Radar"), range 200 blocks, rotates with the player's yaw, green sweep line, dots: blue = military units (soldiers, vehicles bigger dots), red = city units (golem big, cannons squares, defenders small), yellow = the capture flag, white triangle = the player. The server sends a compact snapshot (`RadarPayload`: up to 300 dots as type, relative x/z bytes) every 10 ticks to players who have it on and hold or have the radio in their bag.
2. Command centre screen: a large item-frame wall of 3 x 3 filled maps updated every 40 ticks with the same dots (use `MapItemSavedData` colour writes) IF workable; if not workable in this version say so in the report and skip (the HUD radar is the requirement).

## Smoke grenade and flare
1. `smoke_grenade` item (kit gets 8, stack 16): thrown with the use key (a thrown projectile with an arc, 20 ticks fuse), bursts into a thick white/grey cloud 8 blocks wide for 14 s (many `CAMPFIRE_COSY_SMOKE`/`LARGE_SMOKE` particles). AI line of sight: any target check where the ray passes through a smoke cloud fails (store active clouds in a list in `Smoke.java`, `Smoke.blocks(a, b)`), for both sides. Colours: white (also green and red variants via crafting dye? keep white and red).
2. `flare_gun` (kit, one): use key fires a flare straight up (speed 1.2, goes 50 blocks, then hangs 25 s on a parachute-like slow fall): a bright `LIGHT` block (level 15) follows it, tiny sparks; lights the area so night battles are visible. Flares also draw one flak shot away from jets (city cannon flak chance halves within 40 blocks of a live flare).
3. 3 flare shots in the magazine, reload 40 ticks (same reload system).

## Siren and war sounds
1. On LAUNCH: a 10 s air-raid siren over the base and the city (alternating `EVENT_RAID_HORN` pitches and a rising/falling `BLOCK_NOTE_BLOCK_PLING` sweep through a repeated sound loop on the server; or custom ogg if `ffmpeg`/`oggenc` exists: generate a siren wail with Python and add `res/assets/warmachines/sounds.json` + `sounds/*.ogg`; vanilla repeating is acceptable and must be said in the report). Heard by everyone within 400 blocks.
2. Distant battle ambience while the war is on, for a player more than 120 blocks from the fighting: random low-volume `GENERIC_EXPLODE` at pitch 0.4..0.6 from the direction of the city centre (once per 3..8 s), faint gunfire clicks. Stops on call-off. At most 1 ambient sound per 20 ticks.
3. Victory fanfare: a goat-horn/raid-horn chord and fireworks over the winning side's base or the castle for 20 s. Defeat: a low bell toll.

## Capture the flag
1. The city's castle has a flag at the top of the keep (a banner on a pole, placed by phase 10, position stored in `warwar.sites`). `Flag.java` ticks every 10 ticks in war: if at least one MILITARY unit is within 4 blocks of the flag and no CITY unit is within 18 blocks of it, capture progress +10 per tick-batch (full at 200 ticks = 10 s); the banner colour turns to the military colour progressively; a boss bar "CAPTURING THE KEEP" shows to all players; progress decays when contested. Full capture = VICTORY for the military (the same ending as defeating all defenders). If the city recaptures (only if the flag is captured and CITY units stand alone near it for 10 s), it resets. In peace the flag is untouched.
2. The flag is a CITY objective for AI: knights always keep 3 units near it; the war manager sends 2 paratrooper squads to take it.

## Medals and scoreboard
1. Sidebar objective (vanilla scoreboard) while the war runs: "WAR" with lines: Military units, City fighters, Your kills, Time. Updated every 20 ticks.
2. Per-player stats: kills (all enemy kills where the player was the attacker: use the kill credit of `playerAttack` damage and projectile owners), vehicles destroyed, assists not needed, bullets fired optional. Medals awarded with a chat message and a title on screen and a firework: Bronze Star (10 kills), Silver Star (30), Gold Star (75), Tank Buster (3 vehicles destroyed), Sharpshooter (5 kills at 100+ blocks), Flag Taker (captured the keep), Ace (a jet/heli pilot with 15 kills from the vehicle). Stored in `M/warmedals.json`; `/war score` prints totals and medals.
3. End of war screen: a 6-line summary in chat: result, time, kills of each side, your kills, medals earned.

## Checks
T-W9a Radio modes cycle with V and show on screen; each mode works as above (log).
T-W9b Artillery strike lands six shells within 14 blocks of the marked spot, whistle sound sent, cooldown honoured, none in peace.
T-W9c Radar payload sent every 10 s... every 10 ticks, correct dot classes (log a sample); `K` toggles; screenshot of the HUD with dots; map screen status said.
T-W9d Smoke blocks a soldier's line of fire (test: soldier cannot hit a golem behind a cloud, can after 14 s); flare lights a dark spot to level 15 and lasts 25 s.
T-W9e Siren sound events issued at launch; ambience events appear while war runs and stop at call-off; rate limits respected.
T-W9f Flag capture works in a scripted test (a lone soldier + no city units): 10 s to VICTORY; contested decay works; boss bar shown.
T-W9g Medals: 10 kills gives Bronze; `/war score` prints; file written.
T-W9h Earlier tests pass.

## Done = checks pass, installed, report written.
