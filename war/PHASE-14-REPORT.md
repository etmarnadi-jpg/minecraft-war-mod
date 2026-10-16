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
27. While the fight waited, golems sent out on a sortie still picked a soldier every half second and swung before standing down (withme run 12): a golem's sortie order is not run while the fight waits.
28. Self-test: the pictures of him boarding were taken a moment too early (before the seat was set): they wait 1.5 s.
29. If he rode to the front in a troop Humvee or truck, he was left sitting in it when the squad got out, and it then drove back behind the line (and its driver got out with the squad): he now gets out with his squad ("Your squad is out at the front: fight with them"), and the driver stays at the wheel.
12. Self-test fixes: the kit check counts the ender chest; T-E11 allows the test-only jet take-off; T-E13 accepts him inside the big tank's deck; T-E15 checks he rides as a passenger; T-WH5/6 stop check could skip a tick.
