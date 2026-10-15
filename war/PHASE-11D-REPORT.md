# War phase 11D: seeing out of every vehicle, and soldiers who fight smart

15 October 2026

## Result
- You can now see out of every seat. How much of the view your own vehicle blocked, before and after:

| Vehicle seat | Before | After |
|---|---|---|
| Helicopter, pilot | 97% ahead, 91% to the sides | 0% |
| Helicopter, cabin | 83% ahead | 3% or less |
| Helicopter, door guns | 1% or less | 2% or less |
| Gun Humvee, driver, passenger, back seat | 99% to 100% | 1% or less |
| Gun Humvee, gunner | 61% | 1% or less |
| Troop Humvee | 68% to 100% | 1% or less |
| Truck | 97% to 100% | 1% or less |
| Fighter jet | 86% to 94% | 0% |
| Big tank, driver | 10% to the sides | 4% or less |
| Big tank, machine gunners | 12% to 15% | 1% or less |
| Big tank, walk-in cabin | 2% to 8% | 3% or less |
| Car | 0% | 1% or less |
| Small tank | 0% | 0% |

- Other people still see the whole vehicle; only your own view from inside is opened up.
- Every new tactic was used in the test war and has a picture in `war/screens/`:

| Tactic | What happens | Picture |
|---|---|---|
| Cover | a soldier shot at runs behind a block within 3 seconds and leans out to fire | `phase11d-cover.jpg` |
| Walking behind vehicles | soldiers walk beside a Humvee or tank on the way in | `phase11d-moving-cover.jpg` |
| Running from shells | people run out of the spot where a shell or boulder will land | `phase11d-shell-cover.jpg` |
| High ground | some riflemen climb a hill in front of the city and shoot from it | `phase11d-high-ground.jpg` |
| Taking turns | half a squad moves while the other half stands and fires | `phase11d-bounding.jpg` |
| Going round the side | 8 men go round the weaker side of the wall | `phase11d-flank.jpg` |
| Two-sided attack | the second wave splits left and right | `phase11d-pincer.jpg` |
| Falling back to the medic | a badly hurt soldier walks to a medic, gets healed, and goes back | `phase11d-retreat.jpg` |
| Pinning down | machine guns keep firing where the enemy was; archers there duck | `phase11d-suppress.jpg` |
| Following the tanks in | soldiers walk behind tanks through the broken gate | `phase11d-armour.jpg` |
| Charge out of the gate | 12 knights and swordsmen run out, fight 20 seconds, and come back in | `phase11d-sortie.jpg` |
| Blocking the gap | 4 swordsmen and a golem stand in the broken gate | `phase11d-plug.jpg` |
| Saving the flag | more defenders run to the keep when soldiers reach the flag | `phase11d-retake.jpg` |
| Spotting | jets, snipers and flares mark city fighters on the map wall | `phase11d-scout.jpg` |
| Leaders | soldiers near an officer fire faster; archers near a knight too | `phase11d-morale.jpg` |

- The war is still fair. The three test wars with no player:

| War | Winner | Time | Army at start, at the end | City at start, at the end |
|---|---|---|---|---|
| 1 | Army, took the flag | 11 min 41 s | 103, 51 | 142, 8 |
| 2 | Army, took the flag | 9 min 40 s | 109, 48 | 142, 6 |
| 3 | City held | 12 min 0 s | 98, 35 | 142, 4 |

- To keep it fair, the paratroopers hit a little less hard (the first three test wars, before that change, were all won by the army).
- The new tactics cost the game almost nothing: at most about 2 thousandths of a second a moment.
- The full test: 300 checks passed, 1 failed (an old check, see below).

## What you should do
- Nothing needed: the new mod is installed in the main Minecraft (the Java app). Your Java Play copy is unchanged.
- To see it: get into any vehicle and look around; then start a war and watch the soldiers duck behind blocks, the knights charge out of the gate, and the medics.

## What is not working
- In a real war the knights almost never charge out of the gate: once the army is inside the walls, the charge waits, and in the test wars the army got in within the first 1 to 2 minutes. The charge works when it can happen, as the test at the gate shows.
- The two-sided attack picture and the spotting picture are weak: you cannot really see the two routes, and the map wall picture is dark.
- One old speed check failed once in the full test (a golem fight from phase 6 took a little too long in one moment). That part of the game was not changed in this phase; why it happened was not found.
- The car's side view and the helicopter's door guns now show a sliver more of the vehicle than before (about 1 to 2% of the view).
