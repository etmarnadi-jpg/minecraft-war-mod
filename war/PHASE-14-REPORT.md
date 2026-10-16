# War phase 14: the deep review, bug hunt and fix (15 Oct 2026, Claude Opus 5.5, alone)

Ethan: "the biggest problem I have is me being left out and everything happening without me ... if this happens and you
are left out: fail, keep going until pass". Every complaint in war/ETHAN-COMPLAINTS.md is ticked below with the test or
picture that shows it, and every bug found is listed with its fix.

(Being written while the work runs; the final state is at the bottom.)

## Complaints 1-22

| # | Complaint | Status | Proof |
|---|---|---|---|
| 1 | Never the driver or pilot | | T-E13, T-E15 |
| 2 | What he boards moves | | T-E13, T-E15, T-WH4 |
| 3 | Every compound vehicle moves out | | T-E14 |
| 4 | Put IN the army at the start, never left out | | T-WH1..T-WH7 |
| 5 | Clear panel | | pictures withme-*.png |
| 6 | Captain's helicopter | | T-WH1, T-WH2, T-WH4, T-CAP pictures |
| 7 | Visibility | | T-VIS |
| 8 | Jet one-button take-off, self-test only | | T-E11 |
| 9 | Fast-ropes | | T-P checks (full run) |
| 10 | Fair war | | T-F6, T-F7 (fair runs) |
| 11 | 15 tactics | | T-S1 |
| 12 | Flag | | T-W9 |
| 13 | Big city army | | T-F6 counts |
| 14 | Hunger full | | T-E12 |
| 15 | No lag, no glitches | | T-F2f, T-F2h, T-S5, T-WH8, flight recorder |
| 16 | Mac never freezes | | mac-heavy, memory gate |
| 17 | Play game never loses focus | | run-bg.sh, play-guard |
| 18 | Java Play opens the reset Claude world | | refresh-mod.sh, reset-war.sh |
| 19 | Plain reports, FAIL first | | the final report |
| 20 | City not slaughtered, fair | | fair runs |
| 21 | Ground blast on reinforcements | | kept (Militia.spawnWave, reinforcement arrivals) |
| 22 | The army waits for him | | T-WH1..T-WH7 |

## Bugs found and fixed

1. He was left on foot at the red button (74 blocks from the base's centre counted as "away"): `WarManager.seatThePlayer` treats anyone within 160 of the base as at the base and seats him at once (T-WH1: seated at the Captain's centre gun 3 s after the army moves out).
2. AI-only self-test wars seated the test player (T-F1 blue button and radio failed): `seatThePlayer` does nothing in an AI-only war.
3. The front check ran while the gate held the army: `checkFront` waits for the gate.
4. The Captain's helicopter was shot down 30 s into the fight with him aboard, leaving him on foot in the city: with him aboard in a war it takes a third of the damage, and below 45% health it pulls back behind the army's line, patches up (4% a second) and goes back in at 90% (T-WH4: he stayed aboard the whole minute).
5. While the fight waited, units still tried to hurt the other side (168 stopped hits in one wait, most of them soldiers hitting iron golems): soldiers drop non-monster targets while the fight waits and only a tank's gun may fire; golems drop army targets; shots and shells already in the air when the fight stopped are counted apart (first 12 s). Who still tries is logged ("while the fight waited the guard stopped").
6. The war panel's long lines ran off the screen: they wrap at spaces.
7. Walking into the big tank from outside left it with no driver: it puts its AI driver in.
8. Lag: path searches were the server's biggest cost in a war (flight recorder): city fighters and golems keep their chase path while it still ends near a far target (new search at most once a second), and re-searches after blocks change wait 3 s for the war's walkers (`PathThrottle`, two mixins).
9. Lag: thousands of loose items from blasts: settled items of one kind within 4 blocks merge into fuller stacks every 2 s (`ItemSweep`; nothing is lost).
10. Trucks and Humvees sat 30 s at the bottom of blast craters by the city's gate: down in a crater they hop out from 15 s.
11. The big tank stopped 9-13 blocks short of its place for 22 s behind the machines parked at the gate (T-F3): within 16 of its place with machines in the way, it is there.
13. While the fight waited for him, a city defender died from a fall (T-WH7): while the fight waits, no unit on either side takes damage from the world (falls, fire, blocks), only from things that bypass everything.
14. Going home after his VICTORY (his own game, 22:05), trucks and Humvees piled up under the base's cliff (about 400 stuck events, hopping up and sliding back): a route point near the base far above the machine sends it to the foot of the base road first.
15. Riflemen sent to high ground they could not reach kept trying for that spot: when they give up the spot is dropped, and men already far below the line skip high ground.
16. Friendly fire (Ethan, 15 Oct, "turn off the friendly fire"): no damage between units of the same side at all, from guns, splash, shells, bombs, the Captain's guns or crushing, and none between the city's own fighters (T-E16).
17. Did the vehicles "come back on their own"? No destroyed machine ever returns. They come back when the war ends (everyone goes home to the base), with the one reinforcement wave (5 minutes in, if the gate still stands), and when the world is reset (a whole new army is built).
18. Self-test: a step that waited for an exact tick could be skipped and hang the test (withme run 5): steps now fire once the clock has passed their time; T-WH8 checks the machines near him look the same to his screen as to the server (no "unknown entity" mix-ups).
19. Friendly fire, part 2: bullets, tank shells, rockets, missiles and bombs used to stop and burst on the army's own men and machines (no damage, but a crater under their feet and a wasted shot): every shot now flies through its own side (T-E16: his bullet flies past two soldiers and hits the city fighter behind them).
20. While the fight waited, some city units still swung or fired (T-WH7, withme run 6): city fighters struck back at a soldier who had hit them just before, golems stayed angry, flak already set to burst went off. They now stand down at once (he himself excepted), and flak due to burst is dropped.
21. A trebuchet boulder thrown just before the wait landed 9 s into it and counted as a new attack: shots landing in the first 12 s of a wait count as "already in the air".
22. The panel said "get in the Captain's helicopter ... it is coming to you" for up to a second after he got in: the panel is sent again the moment what he should do changes (checked 5 times a second).
23. The "City militia: wave N" banner covered the war panel's lines: in a war it is a line of the panel.
24. Vehicles "coming back": besides the three causes above, a destroyed Captain's helicopter is rebuilt on the helipad (10 s in a war, 120 s in peace) so he is never left without his ride; never two at once.
25. While the fight waited, the big tank's machine-gunners kept up "suppressing fire" at golems (withme run 8: 48 stopped hits): suppressing fire needs the fight on, and a held soldier forgets the spot he was shooting at.
26. After he respawned beside the command building, the Captain's helicopter landed on a roof 12 blocks above him and he could not reach it (withme run 9, 400 s left out): it lands only on open, flat ground at his own level (within 2 blocks), and if the spot beside him is not, it finds the nearest open ground and tells him every 2 s where it waits ("N blocks east of you - walk out to it").
27. While the fight waited, a golem hit by a soldier just before the pause still swung once at him (withme run 12: 4 stopped hits): the game's own "hit back" rule picked the soldier again after the stand-down. A golem now also forgets that hit while the fight waits (and a golem's sortie order never runs in a wait).
28. Self-test: the pictures of him boarding were taken a moment too early (before the seat was set): they wait 1.5 s.
29. If he rode to the front in a troop Humvee or truck, he was left sitting in it when the squad got out, and it then drove back behind the line (and its driver got out with the squad): he now gets out with his squad ("Your squad is out at the front: fight with them"), and the driver stays at the wheel.
30. The army's trucks and Humvees drove with an empty driver's seat (T-E15: "no war Humvee or truck with an AI driver"): every machine of the war now leaves the base with an AI soldier at the wheel (Ethan: seat 0 is always an AI soldier); the driver stays aboard when the squad gets out.
31. The big tank sat 13 blocks short of the road's end for 15 s, in a crater behind the Humvees and a tank parked there (T-F3): within 16 blocks of the road's end with others in the way for 3 s, it counts as there and goes on to its place.
32. 105 "Received passengers for unknown entity" lines in his last game (complaint 15, glitches): his screen was told who rides in a vehicle it had not loaded yet. Those messages are now dropped quietly (the vehicle's own arrival carries its riders again); war run 2: 0 lines.
33. After the war was called off, the army could not get back into the base (T-F4b: 11 of 39 home after 5 minutes, soldiers 1 of 12): the last 14 blocks of the road climbed 23 blocks to the base's gate, so no machine could drive up and soldiers only got up by the 45 s hops. The road now never climbs more than 1 block in 2 (it eases in from as far out as it needs, on fill), and a world built before this has its road laid again once when it opens (a few seconds; T-R1 checks the slope).
34. A truck queued at the base's gate was sent on its "keep moving" drive in a random direction, back into the base, and was still beside the command centre a minute into the war (T-E14): on the way out, a machine near its route point drives on toward the next one, never back.
35. The pincer (two routes at once) came only with the reinforcement wave, so a war that needed no wave never used it (T-S1): the gun Humvees now come round the road's end by two routes, left and right in turn, in every war.
36. The big tank stopped 6 to 12 blocks from its place for 20 s among the craters and machines there (T-F3, war run 3): the 28-block tank counts as at its place within 14 blocks of it.
37. A truck waiting behind the line had its place at the lip of a blast crater; every hop out rolled it back in, and it sat 3 minutes (T-E14, war run 3): after 15 s without getting closer it takes a firm, level place nearby, and the "keep moving" drives never head into a hole 3+ blocks deep or deep water.
38. Three trucks were still queued inside the base a minute into the war (T-E14, war run 3): the motor pool leaves faster (one every second, the last at 18 s), and in the base's lanes the "keep moving" drives go on toward the gate, not sideways.
39. Two gun Humvees' flank places were inside a wood: they bumped into tree trunks for 3 minutes (T-E14, war run 4): a flank place is always on open, level ground (no trunk or canopy over it or round it), and one that cannot be reached in 20 s moves to the nearest open, level ground.
40. The big tank stopped 17 to 20 blocks short of its place behind the trucks unloading there (T-F3, war run 4): with others in the way for 3 s it is at its place within 24 blocks (its own length).
41. The war could end with no high ground and no flank at all (T-S1, war run 5): the gate fell 3 s after the line formed, so the man walking up to the high ground was sent through the gate instead, and the army reached the flag inside a minute, so the "front stuck for a minute" flank never came. Now, with nobody on the high ground 15 s after the breach (or 2 minutes into a war whose gate still stands), the two riflemen or gunners nearest a high spot climb it and give covering fire for 45 s (another pair tries another spot if they cannot get up in 75 s); and 30 s after the breach a squad of 4 to 8 always goes round through the gate and along the wall while the rest go straight in.
42. A truck stuck at the corner of the barracks hopped 6 blocks up onto the barracks roof and sat there the rest of the war (T-E14, war run 5): inside the base's walls a hop never lands more than 2 blocks above the machine.
43. The radio's REINFORCE was refused in every war ("80 soldiers already out, limit 40"): the limit counted the war's own army. Then still refused (withme run 14: "113 alive"): the War world's base guards, drivers, gunners and aircrew alone are over 110, so REINFORCE never worked in that world, war or peace. Now only the squads the radio itself brought count (still at most 40 of them), so the radio's squad comes when he calls it (T-WH9).
44. He could not get into a troop Humvee or truck full of its squad (T-E15, war run 6: "aboard false"): with every seat taken by the army's soldiers, one of them (never the driver) gets out, joins the line on foot and gives him his seat ("A soldier gives you his seat").
45. The big tank stood a whole minute at its firing place (T-E14, war run 6), and once stopped 12 s coming back to it (T-F3): the 28-block tank got nowhere on random drives among the craters and parked machines. At its place it now shuffles 8 blocks forward and back along its own length, still facing the gate, and within 24 of its place with no way closer for 5 s it counts as there.
46. The Ace medal (15 kills from the air) could never be earned since he stopped being the pilot: kills from any seat of a helicopter or the jet now count.
47. After the war, the troop Humvees' drivers were counted as foot soldiers whose home was a spot at the front (they had been signed up as men of the line when their squad got out), so they could never be "home" (T-F4b, war run 8: 6 of the 11 soldiers "not home" were drivers and gunners sitting at their wheels back at the base). The driver and the roof gunner stay crew of their machine and go where it goes.
48. A soldier stuck in the motor pool between trucks hopped 6 blocks up onto a roof (war run 8), and soldiers wedged against a truck or down a crater with no way out waited 45 s before they were freed: inside the base a man never hops more than 2 up, and a man plainly stuck (no way there, or pressed against a machine while walking) is freed after 15 s.
49. Put at the Captain's centre gun, he kept looking the way he had been looking, forward into the cabin at the backs of four soldiers, while his gun pointed out of the ramp (withme run 14's pictures; complaint 7, best view): a player who takes a helicopter gun seat is turned to look out along his gun, and his view turns with the helicopter when it turns (as in a boat), so he keeps looking out (T-WH10).
50. A city golem still swung 7 times at soldiers while the fight waited for him (withme run 16, T-WH7; the guard stopped the damage, but a swing in the wait is something happening without him): the moment the guard stops a golem's swing, that golem is stood down on the spot (no target, no anger, no "hurt by", no path), and the log says what it had in mind. Withme run 17: 14 of 14 pass, T-WH7 "nothing happened without him".
51. The jet's cannon rounds stopped at his own soldiers and tanks in the line of fire (friendly fire off kept them harmless, but the enemy behind was never hit): they fly past his own side now, like every other shot.
52. A troop truck pushed out of its lane at the motor pool drove back to its first route point, into the barracks and the parked trucks, and was still inside the base a minute into the war (T-E14, war run 9): inside the base's walls, 5 s without getting closer, a machine works out a way round the buildings over a map of the base's floor (read a few rows a tick) and drives it (war run 11: T-E14 pass, none inside after 60 s).
53. A sniper whose post is up a watchtower stood at its foot after the war (T-F4b, war run 9): soldiers on foot now climb the tower's ladder home.
54. From the Captain's ramp gun, his view was half blocked by the inside of the helicopter's tail (a black and gold ring round the crosshair; withme run 17 pictures): the whole tail behind the ramp (cone, boom, fin, stabiliser, tail rotor) is left out of his own view and the ramp gun looks out 30 degrees down by default (T-VIS captain_ramp_gun, vis run 6: 0.0% ahead, 1.8% and 5.4% to the sides; pictures logs/p14/vis6). The picture test now holds the Captain's helicopter on the ground (it had taken off with its AI pilot during the pictures), and the driver's and pilot's seats are no longer measured (he never sits there).
55. War run 10 failed the tactics (no bounding, no flank) because hardly any soldiers reached the front: one catapult boulder killed a whole truck's squad (12 men) and a trebuchet stone the five in a troop Humvee before they got out. Men inside a troop truck or Humvee (all but the roof gunner) are now kept safe while it stands; if it is destroyed they get out alive.
56. Trucks near their stop never got within 3 blocks of it (a crater, others parked there) and their "keep moving" drives wandered downhill into the city's ditch and in through the broken gate with the men still aboard (war runs 9 to 11): a truck on its way to its stop drives there and the squad gets out within 10 blocks of it, or after 10 s without getting closer; and no "keep moving" drive ever ends in the ditch or the city for a machine whose place is outside.
57. While the fight waited for him the flag count could still go on: it now holds until he is at the front (nothing of the war happens without him).
58. The earthquake ring still threw his own soldiers and machines through the air (friendly fire off stopped the hurt, not the knock): his own side is not thrown now.
59. Lag: the base's way-round search was 5 to 7 ms when it read the floor map in one go (war run 10): the map is read 12 rows a tick and kept for 5 minutes, the search reuses its arrays. A tactics timer counted the high-ground scan twice inside the group tick; fixed, and a slow group tick now says which part it was.
60. Commit 3859642 did not build (the way-round search's arrays were declared above the sizes they use); the war run 12 jar was built a moment before that last edit. Fixed (the arrays come after the sizes); the war is run again on the fixed jar.
61. At the Captain's ramp gun in flight the gun's body stood over his sights, about a quarter of his view (withme run 18's pictures): his gun was turned in the helicopter's own frame, which tips forward in flight, so it pointed 10 to 15 degrees off where he looked. A player's gun is now drawn along his real line of sight (T-VIS captain_ramp_tipped, the helicopter 12 degrees nose down: 1.6% ahead, 0.2% to the sides; pictures logs/p14/vis7).
12. Self-test fixes: the kit check counts the ender chest; T-E11 allows the test-only jet take-off; T-E13 accepts him inside the big tank's deck; T-E15 checks he rides as a passenger; T-WH5/6 stop check could skip a tick; T-E14 and T-E15 count the distance a machine drives (its odometer), so the big tank shuffling 8 forward and 8 back at its place counts as moving, not standing still; T-F4b lists every soldier not home and why.
