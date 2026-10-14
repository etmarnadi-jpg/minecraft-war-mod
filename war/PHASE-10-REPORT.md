# War phase 10: Stonehaven and Fort Iron (14 Oct 2026)

## The result
- The villagers' city Stonehaven and the army's base Fort Iron are built, block by block, in your "Claude world". Built in your real world at 09:54 on 14 Oct (the world was backed up first, to `backups/Claude-world-before-war-2026-10-14`). Stonehaven's centre is at x 450, z -300; Fort Iron's centre is at x 410, z -720, 420 blocks north of the city along a gravel road from the city's main gate to the base's gate. Your spawn is now the command centre's door at x 416, y 93, z -662.
- Stonehaven: a walled city 200 blocks across with a ditch, round corner towers, a gatehouse with a portcullis, the keep with its flag, a church, the market square with 8 striped stalls, a windmill, a stable with 4 horses, a tavern, a library, a forge and the city barracks.
- Many more houses, as you asked: 108 houses (49 small, 11 middle, 3 large, 45 two-storey townhouses in terraces), plus 9 shops with signs and 2 inns, in rows along every street and 9 side lanes, with 3 wells, gardens and lamp posts. 108 villagers live there, one in each house, every one with a job and a bed. Plus the city's 20 golems, 40 swordsmen, 30 archers, 12 knights, 6 clerics and its cannons, ballistas, catapults and trebuchets.
- Real insides everywhere, as you asked: every building you can walk into is furnished and lit, 203 rooms in all. Houses have beds, tables and chairs, chests, a crafting table, furnace, bookshelves, rugs, curtains and lanterns, the large ones a fireplace too; townhouses have stairs and a bedroom upstairs. The keep has a banquet hall with long tables, fireplaces and chandeliers, an armory, quarters, a study, stores and guard rooms in its towers. The church has pews, a red carpet up the aisle and an altar. Fort Iron's barracks have bunks, lockers and desks; the mess hall, armory, command centre (radio desks, screens, the radar map wall, the red button room), motor pool, tank hangar, the 5 jet hangars, the control tower, the medical tent, the watchtowers and the guard house are all furnished. The test robot counted every room: all 203 have 6 or more kinds of furniture, and none of their 13,265 floor spots is dark.
- Fort Iron: walls with 4 watchtowers, the main gate with a guard house, a runway with 10 jets, 5 hangars, the big tank in its own hangar, a control tower, 10 helipads with helicopters, the parade ground, the motor pool, and the army from the earlier phases standing in their places.
- The command centre: press the red button to launch the war, the blue button to call it off. The sign above them says PEACE or WAR. The radar map wall shows the battlefield.
- You start at the command centre's door (your spawn point is set there).
- The build takes about 2 minutes (117 s in your world). In the last full test no game tick spent more than 23 ms building; in your world one tick took 45 ms once (the first soldiers being made), all others under 25 ms.
- Tests: the last full test passed 268 checks and failed 1 (an old howitzer check from phase 8, see below). Every phase 10 check passed, in 2 full tests and 2 short ones; closing and opening the world kept everything (all 33 unit counts the same, both buttons, the radar wall and the flag).
- Fixed on the way: pressing the red or blue button with a gun in your hand used to shoot the button off the wall (the test found the buttons gone). Now a gun does not fire while you point at a button, lever, door, trapdoor, gate, chest, barrel, bed, crafting table or furnace close by; you just use it.
- The look: 19 test pictures are in `war/screens/phase10-*.png`, and I looked at each one:
  - `city-aerial`: the whole walled city from above: the keep at the top, the market square in the middle, streets in a cross, rows of houses with red, brown and grey roofs in every block, the round corner towers and the gatehouse.
  - `base-aerial`: the whole base from above: the runway on the right with the 5 curved hangars beside it, 10 helipads with helicopters in the middle, the motor pool and parked vehicles on the left, the tank hangar and command centre at the far end, the watchtowers at the corners.
  - `gates`: the city's main gate from the road: the wall, two square gate towers and the portcullis.
  - `keep`: the keep's front with its towers, battlements, tall blue-and-white windows and a red carpet to the door.
  - `street`: a stone street between half-timbered houses with lamp posts, flowers, shop signs and a villager walking.
  - `market`: 8 striped market stalls with chests and crates around a well, golems and villagers, houses round the square, the keep behind.
  - `hangar-bigtank`: the big tank inside its hangar, tool racks, crates and yellow floor lines.
  - `runway-jets`: the runway with its lights, jets parked in the open hangars, the control tower.
  - `helipads`: the rows of helicopters on their pads, hangars on one side, the motor pool on the other.
  - `red-button`: the red LAUNCH WAR panel with its sign and the button.
  - `radar-wall`: the radar map wall in the command centre over the red, black and blue panels with their signs.
  - Insides, seen from where you would stand: `interior-house` (a living room: bookshelves with flower pots, chairs, a curtain, a lantern and the villager who lives there), `interior-townhouse` (table, chairs, barrel, furnace, lantern, window onto the street), `interior-inn` (fireplace, long table, barrels, brewing stands, lanterns), `interior-church` (pews both sides of a red carpet up to the altar, lanterns, stained glass), `interior-keep` (the banquet hall: long tables, knights in armour, a fireplace, banners, a red carpet), `interior-barracks` (rows of bunks with lockers and chests, lanterns), `interior-command-centre` (rows of radio desks with screens in front of the radar wall and the button panels), `interior-hangar` (a jet parked inside with crates, lanterns and yellow lines).

## What Ethan should do
- Open Minecraft with Spotlight "java" as usual and load "Claude world". The new mod went in at 09:51 on 14 Oct while the game was closed (checked byte for byte).
- You appear at the door of Fort Iron's command centre. Walk in: the red button launches the war, the blue one calls it off. You can also launch it with the Command Radio (V to choose, right-click to send) or by typing /war launch.
- To visit the city, follow the gravel road out of the base's gate: Stonehaven is 420 blocks along it (x 450, z -300).
- Your "Java Play" copy still has the old mod and the old world until the manager refreshes it.
- If you ever want the old world back, it is in `backups/Claude-world-before-war-2026-10-14`.

## What is not working or not proven
- Nothing here was played by hand. Everything was checked by the test robot, by its pictures, and by the log of the real build.
- A few spots are not perfect: outside in the city, 3 of the 400 spots the test samples are a little dimmer than wanted at night (under light 10; none inside any building); the army does not yet march across the 420 blocks between the base and the city by itself (that is the next phase, the war manager).
- Paintings are not used (they are not blocks); banners and curtains hang in their place. Tool carts are crates, tyres are dark stacks, fuel drums are barrels.
- The base is 150 by 200 blocks; the parade ground is 41 by 29. The base's soldiers hold their places rather than patrol.
- Building again (/warbuild) puts new units on top of the old ones; it does not clear them first.
- The one failing check in the last full test is old (phase 8): the howitzer's shells left 168 of 216 test-wall blocks standing where it wants at least 173 (80%). In the first full test two other old checks failed once (the jet seat ejection and a turret aim) and passed in the second.
- While the land loads during the 2-minute build the game stutters: about 480 short pauses over 0.1 s (the longest 0.23 s). It happens only during that one build.
