# War phase 9: war feel (14 Oct 2026)

## The result
- Phase 9 is built and tested by the test robot. The last full test: 255 checks passed, 2 failed (two old checks from earlier phases, see the last section); all 29 war feel checks passed in it. The short test of the war feel alone, on the final mod: 32 passed, 0 failed.
- The Command Radio (a new item, also in your starter kit):
  - Hold it and press V to pick one of 4 orders; right-click sends it. A green line above the hotbar (same look as the jet's screen) shows the order, for example "RADIO 2/4 ARTILLERY STRIKE reloading 36 s".
  - 1: LAUNCH WAR (and, during a war, CALL OFF THE WAR).
  - 2: ARTILLERY STRIKE at the spot you look at, up to 600 blocks away. Red smoke rises there at once, up to 4 of your howitzers turn and fire, you hear the shells whistle down, and 8 seconds later 6 shells land. In the test all 6 landed within 13 blocks of the spot, the first at 8.0 seconds. Only in a war, then once every 45 seconds.
  - 3: calls the Captain's helicopter (again: its next order, follow, attack the city, return).
  - 4: REINFORCE: 6 soldiers (2 riflemen, 2 machine gunners, a medic, a sniper) come and walk to you. Once a minute.
- The war starts and ends properly:
  - Launch: an air-raid siren for 10 seconds (heard 400 blocks away), "WAR! The army is moving out.", and a WAR score box on the right (your units, city fighters, your kills, time).
  - During the war, far from the fighting, you hear distant booms and gunfire. None after it ends.
  - The end: a 6-line summary in chat (result, time, kills on each side, your kills, your medals). A win brings horns and fireworks.
- Radar: with the radio in your bag, press K. A round green radar screen shows at the top left with a turning sweep, N on the rim, and dots: blue = your army (vehicles bigger), red = the city (golems big, siege machines as squares), yellow = the flag, white = other players. Range 200 blocks. In the test it showed all 13 units on the field. K again turns it off.
- The map wall: a wall of 3 x 3 maps in frames in the command centre shows the same radar picture, painted every 2 seconds.
- Smoke grenades (white and red): throw one and a thick cloud stands for 14 seconds. Nobody can see or shoot through it. In the test a soldier fired 0 shots at a golem behind the smoke for 10 seconds, then fired again once it cleared.
- The flare gun: at night it shoots a flare 50 blocks up; it hangs as a white-hot ball and lights the ground under it to full brightness for 25 seconds, then goes out.
- Capture the flag: stand at the keep's flag with your army and no city fighter near. A green bar "CAPTURING THE KEEP" fills in 10 seconds while the flag turns green from the bottom up. A city fighter coming near holds it back. Full = VICTORY, fireworks, and the Flag Taker medal. In the tests it was taken in 9.8 to 9.9 seconds and the banner ended all green with a black border.
- Medals: Bronze Star (10 kills), Silver Star (30), Gold Star (75), Tank Buster (3 vehicles), Sharpshooter (5 kills from 100+ blocks), Flag Taker, Ace (15 kills from the air). Each comes with a big title, a chat line and a firework, and they are kept for good. Type "/war score" to see yours.
- New recipes: the radio, smoke grenades, the red smoke grenade and the flare gun.
- Everything new is light on the computer: every new part costs under 1 ms a tick on average (across the tests: the radar 0.06 to 0.12 ms, the map wall 0.29 to 0.61, the flag 0.24 to 0.44, the radar screen 0.01 to 0.02 ms a frame).
- The look: 11 test pictures are in `war/screens/phase9-*.png`, and I looked at each one:
  - `radio`: the radio in hand and the green radio line "RADIO 2/4 ARTILLERY STRIKE (war only)".
  - `radar`: the radar screen top left with the sweep, N, your blue dot, the yellow flag and the red city units, and soldiers, knights and a golem on the field.
  - `mapwall`: the 3 x 3 map wall in green with the radar's rings and dots, and the radar screen top left.
  - `artillery` and `artillery-impact`: the red smoke column on the target, the first dust of the shells landing, the radio line "reloading", and the red chat line "Artillery: fire mission ... impact in 8 s".
  - `scoreboard`: the big "BRONZE STAR" title, "10 kills", the WAR score box and the "/war score" answer in chat.
  - `smoke`: a red smoke cloud on the left and a white one on the right, the red grenade in hand.
  - `flare-ground`: at night, the ground under the flare lit up bright.
  - `flare-sky`: the flare hanging as a white-hot ball in the night sky, below the moon.
  - `flag`: the bar "CAPTURING THE KEEP" at the top, the flag half red, half green, a soldier beside it, the radar top left.
  - `victory`: the big "FLAG TAKER" title, fireworks, and the victory summary in chat.

## What Ethan should do
- Open Minecraft with Spotlight "java" as usual. The new mod went into it at 05:51 on 14 Oct while it was closed (checked byte for byte).
- Your "Java Play" copy still has the old mod until the manager refreshes it.
- To try it: take the Command Radio from the starter kit (or the creative tab), press V to choose an order and right-click to send it. Press K for the radar.

## What is not working or not proven
- Nobody has played it with real hands yet: everything above was done by the test robot.
- The base, the city's keep and the command centre are built in phase 10. Until then the map wall and the capture of the keep's flag do nothing in your world (the test built its own wall and flag).
- Dropping paratroopers by radio is left to phase 11 (the war manager).
- The siren uses Minecraft's own sounds (the raid horn and a rising note-block wail), not a recorded siren.
- If none of your howitzers is within 420 blocks of the target, the strike still comes, fired by guns off the map (you see no muzzle flash).
- The radar screen is 120 pixels across on a big window; on a small window it shrinks to a third of the screen's height (80 pixels in the test's window).
- Villagers do not show on the radar and do not count as kills.
- Flak firing at half speed near a flare is in the game but was not tested.
- In the 3 full tests the picture of the flare in the sky showed the flare only as a faint small dot. I made its white-hot ball brighter (a new flash every game tick instead of every other one); the short test on the final mod shows it as a bright ball. That last change was not run in a full test (only in the short test).
- The full tests (3 allowed, 3 used):
  - Full test 1: 254 passed, 3 failed. The radio check read the line above the hotbar before the game had shown it (a busy computer): fixed in the test (it now waits up to 36 ticks). The other 2 are old checks below.
  - Full test 2: 253 passed, 4 failed. The radar check counted 2 golems where the test put 1: a golem from an earlier test was 143 blocks away, and the radar was right to show it; the check now wants at least 1. The other 3 are old checks below.
  - Full test 3: 255 passed, 2 failed, both old checks below. All 29 war feel checks passed.
- Old checks that failed once or twice and passed in the other full tests (not touched by me): the jet's bomb timer on its screen (fails often; it said "BOMB 1s" a moment after the bomb came back), Shift + F hitting the zombie (failed the same way in phase 7), the big tank's worst drawing time once 4.7 ms (want under 4; its average 0.04 ms), the gun Humvee's barrels spinning, the walk-in tank's gunner turning the turret, and F breaking glass on foot (it passed in full tests 2 and 3).
- Old test changed: the recipe count now expects 20 recipes. The starter kit now also gives the radio, the flare gun and 8 smoke grenades.
