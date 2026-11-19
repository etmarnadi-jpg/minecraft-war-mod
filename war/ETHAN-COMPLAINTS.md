# Everything Ethan has asked for or complained about in the WAR game (to 15 Oct 2026, 21:40)
Every line below must be true in Java Play when the job is finished. Check each one with a test or a picture and tick it in war/PHASE-14-REPORT.md.

READ FIRST (all of these): 1. this file, 2. war/NEXT-SESSION.md, 3. PICK-UP.md, 4. war/PROGRESS.md (bottom), 5. war/SPEC-11F-deep-debug.md (the deep-debug job, with its addendums), 6. war/NEXT-OPUS-SESSION-ASKS.md, 7. astra/out/FINDINGS-A.md, FINDINGS-B.md, FINDINGS-C.md, 8. war/SPEC-13-trailer.md (the trailer comes after, not now).

## Riding and vehicles
1. He is NEVER the driver or pilot of any vehicle. He is one of the men sitting down for the ride, ready to get off (Shift). Seat 0 is always an AI soldier (Machine.ensureAiDriver, keepOutOfDriverSeat). The jet has no passenger seat. (Done in the tree: re-check it everywhere, also the big tank, the car and tank he places from the starter kit, and the self-test steps that used to drive.)
2. When he gets in, the vehicle or helicopter MOVES (the crew drive). Nothing he boards may stand still in a war.
3. ALL vehicles at the compound are always moving out during a war and are never stationary (WarManager.keepMoving; check it properly, T-E14).
4. At the start of a war he is put IN the army (WarManager.seatThePlayer: the Captain's helicopter gun seat, else a troop Humvee/truck, else a tank's back seat). He must never be "left out", never "not part of anything". The military must not destroy the city before he can even join a vehicle: check the pace of the first minutes with him present.
5. The user interface must be clear and good ("the UI is ass, I can't do anything"): a clear on-screen panel that says which vehicle he is in, which seat, what each key does (Shift = get off, B = change seat, F = fire, R/use), the war state (army / city strength, the flag), how to start the war (red button, radio) and how to join. Design and test it, with pictures.
6. The Captain's helicopter: CLEARLY the Captain (own look, big marking), 5 machine guns: 4 AI soldiers on the door guns and the fifth (centre/ramp gun) is his; AI pilot; one waits at the base from the start of every war and flies to the front with him aboard. It was "moving in circles": it must fly to the fight first, then fight (WarManager/Helicopter ATTACK mode, fixed in the tree: re-check it by flying a whole war aboard it). Pictures from outside and from his seat.
7. Best visibility in the helicopter and the cars (no blocked view for the rider). Done in 11D (T-VIS): re-check after every change.
8. Jet: one-button take-off (hold W, nothing else) was asked for. Now he never pilots, so the AI pilot takes off by itself; keep the one-button logic only for the self-test.

## The war itself
9. Paratroopers slide down ropes dropped from the helicopters (fast-ropes). Done 11C.
10. Fair war: the military wins about 1 or 2 of 3 AI-only wars, no side wins under 6 minutes, none down 90% in 3 minutes. An "Avengers: Endgame" story: the army looks like it is winning, then losing, then heavy reinforcements make it a fair fight. Done 11C/11D: keep it passing.
11. A lot of strategy and tactics (high ground, shielding, shooting from behind walls and tanks, morale, flanking, suppression, scouting, retreat). The 15 tactics are logged as "[war] tactic: ...". Keep them working.
12. A flag aspect (capture the flag at the keep). Done.
13. The city has a big enough army (militia waves, garrison).

## The game itself
14. Hunger always full, no need for hunger (done: WarMachines.feed).
15. No lag and no glitches: the play logs show "Invalid entity rotation: NaN, discarding." (NaN rotations on the server), "moved wrongly!", "Can't keep up" bursts of 2 to 10 s while the base builds, stuck transports at the motor pool, "Received passengers for unknown entity". Find and fix every one. Streamline with zero quality loss.
16. The Mac must not freeze (16 GB fanless Air): heavy runs one at a time (~/bin/mac-heavy), test gate memory free >= 30%.
17. The play game must never lose focus or steal the mouse/keyboard; tests run in the background (selftest/run-bg.sh).

## How it is played
18. Java Play (Spotlight "java play", ~/builds/minecraft-play) opens a reset world "Claude world" with the village (Stonehaven), the base (Fort Iron), the tanks and all updates; it opens on monitor 2 if at all possible (windowfix mod). reset-war.sh resets it. Never touch ~/builds/minecraft-play from a builder; the manager refreshes it with refresh-mod.sh after the installed jar is verified (cmp).
19. Reports to Ethan: plain words, only the result, what he should do, what is not working. FAIL first if anything fails.

## Added 15 Oct 22:40
20. The villagers (the city) were "absolutely slaughtered": bigger and faster militia waves (Militia: 10 waves, cap 110, 9+6+2 per wave, a wave every 75 s, the first after 45 s) are in; the Opus session must re-balance fairness (T-F6/T-F7) so the city is NOT slaughtered and the army still wins about 1 or 2 of 3, and the Endgame reinforcement story still works.
21. Ethan LOVES the ground blasting up with blocks flying when reinforcements come: keep it for the army's reinforcements and the city's waves (Militia.spawnWave has it); never remove it.
22. The army waits for him: if he is away from the base when the war starts the Captain is sent to him and the army holds until he is aboard (WarManager.gateHolds). He must never be left out of the attack.

## Added 16 Oct (evening)
33. (rows 23-32 are Ethan's 16 Oct asks, listed in war/PHASE-14-REPORT.md) "There need to be much much much more soldiers protecting the villagers; all I have to do is get in a tank and wipe them out; add iron golems too if needed." In every war he fights in, the city calls its guard when the fight starts: 90 more soldiers (45 swordsmen, 30 archers, 15 knights) and 16 iron golems, each beside a villager (CityGuard); every militia wave is twice as big and brings 2 golems, cap 240. The AI-only fairness wars keep their numbers. Checked by T-WH11.
34. "When I have the jetpack, sometimes it's fair, but for ground soldiers it is over for them if I have the jetpack and guns." Up on the jetpack: his guns throw 3 degrees wider (close in he still hits, from far off about half miss), the city's archers shoot him before anyone else, the city's hits on him do 1.5 times as much, and the jetpack has 25 s of fuel in the air (refills 4 times as fast on the ground; empty, it lets him down slowly). All in PlayerBalance. Checked by T-BAL5 and T-JP10.
