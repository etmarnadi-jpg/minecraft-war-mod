# PHASE 10: build the villagers' CITY and the MILITARY BASE in the world

READ FIRST: 1. war/SPEC-00-MASTER.md (R11, R14, R20, counts) 2. this file 3. PICK-UP.md (Village.java lessons: forceload, one small task per tick, check command results) 4. war/PROGRESS.md 5. Village.java (the TASKS queue, height probes, site scoring) 6. all entity classes from phases 2..9 (their `spawn` helpers)

Both are built by code, block by block, by a new class `WarBuild.java` with the same one-task-per-tick queue as `Village.java` (share it or copy the pattern). No `/place structure`. This time the land MAY be levelled, because we place our own blocks (the old "floating village" trouble came from the structure command ignoring changed ground).

## Entry points
- Marker file `M/warbuild.once` consumed on JOIN (same trick as `warvillage.once`), and the command `/warbuild [city|base|both]` for Ethan's own use. Log lines `[war] ...`, last one `[war] DONE`. Status string readable by the self test.
- Sites: score the 150-block grid like `Village.start` (flat, dry, grass), skipping a 500-block radius around the old village (`M/warvillage.site`, R20). Pick the best site for the CITY (needs a 220 x 220 patch) and the best for the BASE (needs 200 x 150) at 380..650 blocks from the city, preferring a straight open approach. If no patch is flat, level the best one: cut hills down to the median height (limit 12 blocks cut; if more is needed pick another patch), fill hollows with dirt on stone down to 10 blocks deep, grass on top, remove trees/leaves/water/lava above. Never leave floating ground; check by probing the column under every corner after building (`/warcheck` does this).
- Remember `city`, `base` centres and facing in `M/warwar.sites` (like `warvillage.site`), read at startup. `World spawn` and the player's spawn point go to the base command centre; the player is teleported there on first build.
- Chunks: `forceload` the area in 3 stages while building, wait for load, `forceload remove` when done. Check each command's result and retry; never assume.
- Budget: at most about 3000 setBlock per tick (flags 2 | 16 where possible, no neighbour updates), measure TPS in the log; fill with the fast `fill`-like loop per chunk column.

## THE CITY "STONEHAVEN" (centre C, 200 x 200 inside, gates on S and E)
Ground level Y0 (levelled). Everything below is relative to Y0.
1. Outer wall: stone bricks with a mossy/cracked mix, 10 blocks high, 4 thick, wall-walk on top (3 wide) with crenellations, ladders/stairs inside. Square with rounded corners. TWO things Ethan needs: the wall is more than 2 blocks high so the vehicles must climb it (the point of R5), and it has TWO gates: main gate (south, 9 wide, 9 tall, iron-bar portcullis closed and wood-doors behind) and east postern (5 wide). Both gates are CLOSED. Also a dry ditch 4 deep, 6 wide outside the wall (so tanks use their climb to get out), omitted at the gates (a stone causeway).
2. Towers: 8 towers (corners + mid-sides), 6 x 6, 18 high, with a cannon platform on top (cannon slot) and interior stairs. 4 big corner towers hold 2 cannons each, 4 mid towers 1 cannon each; extra 2 cannons on the wall-walk by the main gate. Total 12 cannons (R16). 
3. Streets: a main street from the south gate north to the keep (7 wide, dirt path/gravel/cobble mix), a cross street east-west, a ring street inside the wall (5 wide). Lamp posts every 12 blocks (fence + lantern).
4. Houses: AT LEAST 100 (Ethan 14 Oct, looking at the old village: "there should be many more houses, this is very limited"; the city must look like a dense real city, with rows of houses along every street, shops, inns, two-storey townhouses, side lanes, wells, gardens, lamp posts; if the 220 x 220 patch is too small for it, use up to 260 x 260), three sizes plus two-storey townhouses (small 6x6, medium 8x10, large 10x12), mixed oak/spruce/birch/stone, pitched roofs from stairs, doors, windows (glass panes), planter boxes, each with beds (one per villager), a table, a chest, a crafting table, a light (lantern/torch). Doors face streets. Placed in blocks along the streets with garden gaps.
5. Market square (30 x 30) beside the main street: stalls with wool awnings, barrels, a central well (stone brick, working water), a fountain statue optional.
6. Church (14 x 28, bell tower 26 high, pews of stairs, a bell block, stained glass from stained-glass panes).
7. Blacksmith/forge (anvil, blast furnace, smithing table, grindstone, lava pit fenced), farmland (two big farms 24 x 24 with water channels, wheat/carrot/potato, scarecrows), a mill, a stable with horses (4), a library with lecterns and bookshelves, a tavern.
8. Barracks (2 buildings, 14 x 20, bunk rows, weapon racks) for the defenders, and a training yard with dummies.
9. CASTLE KEEP at the north end: 40 x 40 footprint, 24 high main hall, 4 corner towers 32 high, drawbridge-style gate, throne hall with a throne (stairs + banners), armory, a tall flag (white-blue banner). Inner moat optional. Knights' quarters.
10. 4 courtyards for catapults: place the 4 catapults on stone platforms behind the south and east walls (each 9 x 9), plus catapult ammo stacks (decor).
11. Villagers: 60, spawned in houses next to their beds; give professions by placing job-site blocks (composter, lectern, blast furnace, smithing table, cartography table, fletching table, barrel, loom, grindstone, stonecutter, brewing stand) near houses so vanilla assigns professions; make the village bell a real `bell` at the market so the vanilla village logic recognises a village (iron golem spawn limits).
12. Defenders: 40 swordsmen (patrol posts on the wall-walk and gates, 8 at the south gate, 6 at the east) and 12 knights (6 in the keep, 6 at the gates); 20 buffed golems standing near gates and market. Villagers must never be in the line of fire at spawn (they sleep in houses).
13. Banners (blue/white) on walls and gates, torches/lanterns everywhere so it is never dark inside (light level 10+ on every walkable block, check `/warcheck`).
14. Nothing may be built outside the wall except the ditch, the causeways, and a road leaving the south gate toward the base direction (gravel path, 7 wide, to the edge of the patch).

## THE MILITARY BASE "FORT IRON" (centre B, 180 x 130, gate faces the city)
1. Perimeter wall: stone + iron bars + concrete fence, 8 high, 3 thick, watchtowers x6 (12 high, light, machine-gun nest: 2 soldiers each in war), main gate facing the city (9 wide), service gate rear. The gate is OPEN in peace (iron-bar gates swung open).
2. Runway: 170 long x 13 wide, black concrete with white dashed centre line and edge lines, numbers painted at both ends, blue edge lights (sea lanterns/lights under glass), taxiway to the hangars, aligned so a jet can take off toward the city. Apron in front of the hangars.
3. 5 hangars (each 28 x 20, 12 high, open front, steel/iron + light-gray concrete, interior floor, tool benches, lights): 2 jets inside each = 10 jets (the runway lets all ten line up and take off in turn). Hangar doors rolled up (open).
4. Tank yard: concrete pad 50 x 36 with 4 tanks parked in rows, fuel tanks (iron/concrete cylinders), a repair gantry with anvil, and sandbag walls. The BIG TANK sits in the Mega Hangar: 30 wide x 44 long x 18 high (the big tank is now about 14 x 28 x 8 with a rear ramp, SPEC-04B), with its own wide ramp to the gate, bright floor lights and a gantry.
5. Barracks x2 (30 x 12, bunk rows of beds, lockers, ceiling lights), mess hall, armory (chests with the guns of the kit and signs; does not matter, ammo is infinite), motor pool with 2 cars.
6. Control tower (30 high, glass top, radar dish decor) with a ladder/stairs.
7. COMMAND CENTER (28 x 18, 2 floors high): a map table room with a big wall map-like painting made from coloured concrete/wool (top-down sketch of the base and the city), the LAUNCH WAR console: a raised dais with a RED button (stone/polished-blackstone button, red concrete frame, sign "LAUNCH WAR") and a BLUE button ("CALL OFF"), plus a status sign updated by the war manager ("PEACE" / "WAR: x vs y"). The buttons are normal vanilla buttons; the war manager catches `UseBlockCallback` on those two positions (stored in `warwar.sites`) and consumes the click.
8. Parade ground (60 x 30) in front of the command centre, painted lines, flag poles (3), 24 soldiers standing in 4 rows (GUARD mode, home = their spot): 10 rifle, 8 gunner, 6 pistol. Sentries at the gate (4) and tower nests (12 of the machine gunners).
9. Spawn: the player spawns at the command centre door; the radio and the kit are given.
10. Lighting: every walkable block in the base at light 10+ (lamp posts, floodlights), no hostile mob spawns inside (lights + `peaceful` is NOT used).
11. No tree or hill remains inside the perimeter.

## ADDITIONS (12 Oct, Ethan asked for helicopters, artillery, the flag and a fair city)
City additions: 30 archers on the wall-walk and towers; 16 ballistae on towers and wall corners (all the 8 towers get 2 ballistae each, beside the cannons); 2 trebuchets in the keep yard (on 11 x 11 stone platforms with ammo piles); 6 clerics (3 at the keep, 3 behind the gates); the castle FLAG: a tall pole on the roof of the keep's central tower with a white-blue banner, its position stored in `warwar.sites`; barracks capacity for the militia wave spawn points (4 spawn spots marked, stored too).
Base additions: 10 helicopter pads (H marked circles, concrete 15 x 15, light ring) arranged in a row beside the runway; the Captain helicopter has its own gold pad near the command centre (empty until called); the 10 gunships stand on the 10 pads, each pre-crewed with 4 gunners and 2 paratroopers (spawned by the builder through the Helicopter/Soldier spawn helpers); 4 howitzer pits (sandbag ring, ammo boxes) behind the parade ground; 4 medics at the medical tent (white tent with red cross banners) beside the barracks; 4 snipers on the best towers; 3 engineers at a workshop; 2 jeeps and 2 troop trucks in the motor pool; the smoke/flare armory (chest with 16 smoke grenades and 8 flare guns).
Also: the radar wall in the command centre (3 x 3 item frames, filled by phase 9 if the map update works) and the status sign. `/warcheck` counts the new units and the flag too. Keep every count within 10% of SPEC-00 "Counts built".

## `/warcheck`
Writes to the log and chat: site coordinates, ground heights min/max inside each, entity counts by kind and side (villagers, swordsmen, knights, golems, cannons, catapults, soldiers by kind, tanks, big tank, jets, cars), number of walkable-block dark spots (sampled), existence of the two buttons and the status sign, wall height sample. It must match the counts in SPEC-00 "Counts built" within 10%.

## Checks
T-W1 Build both from a clean marker; time it; log shows `DONE`; `/warcheck` counts match; TPS never stalls more than 2 s in a row (log "Can't keep up").
T-W2 Ground check: probe 200 columns under the city and the base: every one has solid ground within 3 blocks below the floor (no floating).
T-W3 Wall height: sample 20 points on the city wall: height 10 +-1; ditch depth 4.
T-W4 Buttons exist; sign exists; spawn is at the command centre.
T-W5 Villagers have beds and at least 30 have a profession after 3 minutes; golems >= 20.
T-W6 Restart persistence: close and reopen the game: counts unchanged, `/warcheck` still OK, nothing rebuilt.
T-W7 SCREENSHOTS (selftest takes them via teleport + spectator camera): city from the air (south, 3/4 view), main gate, market, keep, base from the air, runway with a jet on it, hangar interior, command centre console. READ them; describe in the report; fix anything that looks unfinished (floating blocks, missing roofs, bare ground inside).
T-W8 Earlier tests pass.

## Done = checks pass, screenshots looked at, installed; the real world "Claude world" built through the marker (back it up first, to `backups/Claude-world-before-war-2026-10-NN`), report written.


## REAL INTERIORS FOR EVERY BUILDING (Ethan 14 Oct: "there should be legit interiors for every building in the village and the military")
Every enterable building in Stonehaven AND Fort Iron has a real, furnished, lit interior, walkable through a door, with no empty boxes and no dark spots. No building may be a hollow shell or a solid block. Minimum per type:
- House: rooms (living room, bedroom(s), kitchen), beds, table and chairs (stairs/slabs), chest, crafting table, furnace, bookshelves, rugs (carpet), paintings, lanterns, curtains/banners; two-storey townhouses have a staircase and an upstairs bedroom.
- Shop, inn, market stalls, church, forge, tavern, library, barracks of the city, castle keep: counters, shelves, barrels, beds in rows, pews, altar, anvil and furnaces, fireplace, chandeliers, banners, a throne hall with a throne.
- Military: barracks (bunk beds in rows, lockers, desks), mess hall (tables, kitchen line), armory (weapon racks, ammo crates, signs), command center (map table, radio desks, screens as signs/banners, the red launch button room), motor pool and tank hangar (tool walls, tire stacks, lifts, fuel drums), hangars with the jets (tool carts, ladders), control tower (consoles, windows, chairs), infirmary (beds, medicine shelves), watchtowers (ladder, firing slits, ammo), gate houses.
- Light every interior (lanterns, glowstone, sea lanterns, torches in walls) so no walkable block has light below 8.
- Interiors are part of the building tests: /warcheck counts each building's interior features (at least 6 distinct furnishing block types in every enterable building) and the dark-spot sample covers interiors; the builder walks at least one house, the church, the keep, one barracks, the command center and the hangar in first person screenshots and LOOKS at them (phase10-interior-*.png).
- Budget: interior blocks are part of the one-task-per-tick build queue; do not skip interiors to save time or ticks. If steps run short, reduce building count last, never the interiors.
