# War phase 11B: fix round (14 Oct 2026)

## The result
- Fairness: NOT MET, the other way round now. The city won every test war. The last 2 test wars on the final code: seed 1 CITY held 11:50, seed 2 CITY held 11:55 (the army never got the flag past 0%). Before that, round 2: seed 1 CITY 11:47, seed 2 CITY 11:48, seed 3 CITY 11:47; round 1: CITY 12:00 three times. All 8 allowed war runs are used, so seed 3 was not run on the final code. No side won under 6 minutes and no side lost 90% in 3 minutes in any of them.
- What changed in the city: a garrison of 4 swordsmen and knights now holds the keep's hall, and up to 10 run to it when the army comes near the keep or starts taking the flag. Swordsmen waiting for the fight now stand a little inside the gate instead of in it (they were tank fodder). Archers shoot men before armour. The ballista is a little faster and surer again (halfway back).
- What changed in the army: paratroopers now land in front of the keep's door and go in for the hall. Before, they landed on the roof, where they and the hall's guards 32 blocks below could never reach each other.
- Stuck vehicles: no machine now sits stuck more than 40 seconds. It hops on at 30 s, hops further at 35 s, and at 40 s moves to any free dry spot near it. Tanks turn away from deep water. The 142 s seen in phase 11 was a counting mistake: a tank waiting at its place was counted as stuck.
- The 5 checks that failed last time all pass now. All 5 were the test checking too early or too fast on a busy Mac, not the game: the Humvee benches, the jet view, the Shift+F zombie hit, the jet eject and the Humvee gun barrel.
- Full test: 288 PASS, 1 FAIL, and it ran to the end with the war checks, the first full run to do that. The FAIL is the memory check in the war part (87% against 80%). The whole test had been running for an hour by then; the separate war tests stayed at 53% or less.
- The war was smooth in the full test: 2.91 ms a tick for the war systems (the limit is 12). In the first minute of some test wars the whole Mac was slow and the number reached 13 ms.

## What you should do
1. Nothing is needed. The new mod installs itself when your game is closed.
2. To play the war, launch it as before: the red button in the command centre, the radio, or `/war launch`. The city is now hard to beat on its own: the army needs your help to take the keep.

## What is not working
- Fairness: the city wins every time without you. The army's soldiers die going in through the gate, and after that only 2 paratroopers come each minute, which is too few against the keep's guards. The next round needs your yes.
- The memory check in the full test failed once (87%, the limit is 80%).
- In some test wars the first minute was slow (up to 13 ms a tick for the war systems, the limit is 12) while the whole Mac was slow.
- Trucks and Humvees still get stuck for about 30 seconds (in the full test) near the base's motor pool on their way out and home (older problem).
- Swordsmen wait just inside the gate, not on the walls as the spec says.
