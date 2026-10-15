# War phase 12: speed (15 Oct 2026)

## The result
- The game runs at 20 ticks a second in every war and never said "Can't keep up!".
- In the normal wars the server had under one slow moment (over a tenth of a second) a minute; before this phase it had two a minute.
- Frames per second, measured in a 1920 x 1080 window with your settings (more pixels than your full screen, and with the test game kept at low priority, so your own game should do a bit better):

| | Before | After |
|---|---|---|
| Flying the jet over the city | 117.5 average, slowest 1% 49.3 | 119.6 average, slowest 1% 49.5 |
| Inside the big tank | 65.5 average, slowest 1% 35.3 | 61.1 average, slowest 1% 32.5 |
| The whole war | 94.7 average, slowest 1% 39.2 | 95.6 average, slowest 1% 37.1 |
| No war, looking at the city and the army | 122.9 | 120.4 to 126.1 |

- In these wars the targets (60 average, 25 for the slowest 1%) are met in every view. The numbers above are the same before and after, within the difference between one war and the next.
- The final build was also measured once, in the heaviest war of the day (almost 10,000 dropped blocks on the ground): jet 88.2 (slowest 1% 34.2), big tank 57.3 (26.1), whole war 80.6 (29.2). The big tank average was just under 60 in that war.
- The jet, tank, helicopter and Humvee models now take about a quarter less work to draw.
- The radar wall's picture is now made on helper threads, and golems no longer re-plan their walk to the gate every 2 seconds.
- The real Java launcher now gives the game 2 to 5 GB of memory (it was 1 to 3 GB). After a war the game uses about 11% of that.
- Three wars in a row: the frames dropped by at most 12% (the limit is 25%), so nothing had to be turned down.
- All 12 before-and-after pictures look the same. The only differences are moving villagers and one Humvee's random paint colour.
- The full test: 298 checks pass, 3 fail. The one that failed last time (golem speed) passes now. The 3 failures are in parts this phase did not change: one test checked too early (fixed in the test), one wall test that has failed before, and one war where no soldier happened to climb a hill.
- The new version is in your game (12:07, 15 Oct). The next time you open "Java" from Spotlight it also gets the new memory settings. "Java Play" was not changed.

## What you should do
- Play a war as normal. If it ever feels slow, tell the session what you were doing (flying, in the big tank, or watching).
- Decide one thing: should blocks blown up by the army's shells drop only some of their items, like a creeper's blast does? That would make big wars smoother, but fewer blocks would be left on the ground. It is off now.

## What is not working
- In the heaviest war, the server had 37 slow moments (over a tenth of a second) in 4.5 minutes. The goal was at most one a minute. The cause is the thousands of blocks the explosions drop, plus the soldiers and defenders finding their way.
- The game holds about 120 MB more after a war than before it (the goal was under 60 MB). This is the extra land the jet flew over and the dropped blocks. It is not the war mod keeping things.
- Four parts of the war still go over their time limit on the server: tank craters, tank shells, soldiers and defenders.
- Your own game's speed has not been measured yet, because it was not open during this phase.
- "Java Play" still starts with the old memory settings (this phase was not allowed to change it).
- The full test still has 3 failures (above); the fix for the one that checked too early has not been run yet.
