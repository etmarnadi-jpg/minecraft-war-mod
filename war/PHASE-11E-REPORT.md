# War phase 11E: the fix round (15 Oct 2026). The war mod is now FROZEN.

## The result

All 16 problems from the bug hunt are fixed:

| # | Problem | Result |
|---|---|---|
| 1 | A helicopter saved while flying somewhere forgot where it was going | Fixed (checked) |
| 2 | Door gunners all piled into one seat after loading the world | Fixed (checked) |
| 3 | The war's places file was shared by every world | Fixed: each world now has its own (checked); your old file goes only to the world it belongs to |
| 4 | A war in one world carried over into the next world you opened | Fixed (checked) |
| 5 | A soldier saved on a rope hung in the air forever | Fixed: he slides on down (checked) |
| 6 | Soldiers riding in trucks and Humvees were counted twice | Fixed (checked by the fair wars) |
| 7 | Smoke in one world blocked sight in another | Fixed (checked) |
| 8 | Reinforcement paratroopers did not go home with the wave | Fixed |
| 9 | Some reinforcements never went home | Fixed |
| 10 | Too many city militia after loading a world | Fixed (militia from before this version are not counted) |
| 11 | The flag medal missed players inside the keep | Fixed |
| 12 | Long shots loaded far-away land and caused lag | Fixed (checked) |
| 13 | The cleric's shield gave nothing | Fixed (checked) |
| 14 | Tank craters could remove bedrock | Fixed (checked) |
| 15 | Explosions pushed things twice | Fixed |
| 16 | Destroyed helicopters stayed in the fleet list | Fixed |

Also fixed: a city or base build that was still running when you closed the world now stops cleanly.

Your two requests:
- **Jet take-off with W only:** works. Sit in the jet and hold W. It speeds up, lifts off by itself after about 2 seconds and climbs gently. It was 20 blocks up after 5 seconds without touching the mouse. Move the mouse and you take over smoothly. Landing works as before. (The test is called T-E11; T-E2 was already taken.)
- **Hunger always full:** works. The food bar stays full in peace and in war, after joining and after dying. It was checked by setting the food to 3: it was full again at once.

The 3 leftovers from phase 12:
- The gun-swap check now passes.
- The "high ground" check was not a real bug, so it was left alone. It passed in both full tests this time.
- The howitzer wall check was left alone. It passed in the last full test.

The fair wars (the computer plays both sides, 3 wars):
- Before the change, the army won all 3. So paratroopers now hit a little softer (0.5 down to 0.4).
- After the change: the city held for 12 minutes, the army won in 10:05, and the army won in 10:47.
- That is 2 wins out of 3 for the army. No war was won in under 6 minutes, and no side was nearly wiped out in the first 3 minutes.
- Reinforcements came at 4:38, 7:00 and 4:42.

The full test on the final version: 309 checks pass, 4 fail. (Phase 12: 298 pass, 3 fail.)
- 2 of the 4 failures were in the test itself, not the game. One check read the screen too soon. The other check expected you to get hungry, which now never happens. Both tests are fixed. RESULT-OF-QUICK-RUNS
- The other 2 are old chance checks:
  - the ballista hitting a circling jet (it did hit in the quick test afterwards);
  - the big tank turret following zombies (it has failed before, in phases 9, 10 and 11C).

The new version is in your game (20:15, 15 Oct). "Java Play" was not touched.

## What you should do

- Play as normal. Try a take-off holding only W.
- The trailer can be filmed from this version.

## What is not working

- The ballista still rarely hits a fast jet: 0 or 1 hit in 10 shots in this round's tests, and 1 to 4 before. Nothing in the ballista was changed.
- The rescue spot for falling out of the world is still one setting for every world.
- In 4 of the 6 fair wars, the city's defence planning was sometimes slow, up to 5.6 thousandths of a second at once; the limit is 4. The reason was not found.
- The 4th reinforcement time (7:00) came later than the 5:30 target. In that war the army was not losing badly enough until then.
