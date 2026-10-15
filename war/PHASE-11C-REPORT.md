# War phase 11C: fairness fix, rope drops, the reinforcement wave

15 October 2026

## Result
- The war is now fair: in the three test wars with no player, the army won two and the city held one.

| War | Winner | Time | Army at start, at the end | City at start, at the end |
|---|---|---|---|---|
| 1 | Army, took the flag | 8 min 23 s | 108, 61 | 142, 5 |
| 2 | City held | 11 min 58 s | 99, 30 | 142, 4 |
| 3 | Army, city wiped out | 6 min 10 s | 111, 72 | 142, 0 |

- No side won in under 6 minutes, and no side lost almost everything in the first 3 minutes.
- Helicopters now hover over the street in front of the keep, drop two ropes, one from each door, and the soldiers slide down them with their hands on the rope. Nobody gets hurt landing, and the ropes are pulled back up. Your own parachute (Shift+Space) is the same as before.
- When the army is losing (never before 3 minutes, only once a war, never when it is winning), the chat says "Reinforcements are coming in!", a horn blows, and a second wave rolls in: 2 jets, 2 helicopters with rope teams, 2 tanks, 2 gun Humvees and 2 troop trucks. In the test wars it came between 3 and 5 minutes 20 seconds, and then the army pushed back.
- Pictures: `war/screens/phase11c-fastrope.png` (a soldier halfway down a rope), `war/screens/phase11c-capture.png` (the flag turning green), `war/screens/phase11c-reinforcements.png` (the wave's Humvees at the gate), `war/screens/phase11c-heli-fastrope.png` (five helicopters, ropes down).

## What you should do
- Nothing needed: the new mod is installed in the main Minecraft (the Java app). Your Java Play copy is unchanged.
- Your Java Play game was closed at 22:47 on 14 October to free memory for the tests. Open it again when you want to play.
- To see it: start a war and watch the helicopters at the keep's door, and wait for the reinforcement horn if the army is losing.

## What is not working
- There is no good picture of the wave driving down the road: it reaches the gate in about 20 seconds, so the camera caught only one truck on the road.
- In the wave picture you cannot tell the new wave apart from the first army.
- Some base trucks and Humvees still get stuck for a while near the motor pool and on the hill road (as before).
- In the full test, 4 old checks failed (a Mask of Doom picture, the big tank gunner's turret turn, the jet's bomb crater size and its screen timer); none of them is in what changed in this phase. Everything new passed.
