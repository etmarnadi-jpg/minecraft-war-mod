# War phase 8C: the walk-in big tank (14 Oct 2026)

## The result
- Phase 8C is built, tested and in your game. The last full test: 228 checks passed, 1 failed (an old jet check, see the last section). The short test of the walk-in tank alone: 31 passed, 0 failed.
- The big tank is now a huge walk-in machine: 14 blocks wide, 8 tall and 28 long. Inside it is 13 wide, 5 tall and 28 long, on two levels: the deck up top and the bay for the small tanks below.
- You can walk around inside it while it drives. The tank carries you, so you never slide off the back or fall through. In the test the driver drove it 106 blocks, turning right and left and climbing 3 blocks up a hill, with the robot standing on the deck: he stayed where he was in the tank (moved 0.26 blocks at worst, wanted under 0.3). In other checks the robot walked up the ramp into the bay, all round the deck (walls, side gallery, back wall, the edge of the pit, the ammunition rack), and down the stairs and out down the ramp.
- Glass all round, not tinted, as you asked:
  - One clear glass band runs along all 4 walls from knee height to the ceiling, and the roof is glass too.
  - The glass has no colour. In the colour test, the outside looked the same through the glass as without it: 2 to 3% different on the sides and 0.6% through the roof (wanted under 6%).
  - The thin frame bars and the furniture cover only 3.4% of the glass band all round.
  - In the 10 pictures turned all round from inside you see the real land outside clearly: forest, a lake, hills and the sky through the roof.
- The crew really work the tank:
  - The driver sits at a dashboard with 3 screens, and his levers move with the steering.
  - The gunner turns hand wheels and the turret follows his target. He fires only when he is on target.
  - The loader carries a shell from the rack to the gun for every shot.
  - 4 machine gunners stand at the glass, two on each side, and shoot out through it. In the test they killed 8 of 8 husks outside in 4.6 seconds.
  - The commander sits up high with binoculars. A medic stands by a bed in the medical corner.
- Small tanks come out of the big tank:
  - The bay holds 2 small tanks. The back ramp comes down and a small tank rolls out. In the test both came out.
  - Called back, a small tank drives behind the big tank, turns round, and backs up the ramp into its place. In the test it docked again.
  - If you sit in a docked small tank and press forward, it rolls out with you in it.
- Inside you are safe: no damage of any kind, fire is put out, you never get hungry, and you heal 1 heart-point a second (3 in the medical corner, where the medic bandages you). Standing at the ammunition rack fills every magazine ("Resupplied").
- If the big tank is destroyed with you inside, you are put outside beside it on safe ground and the blast cannot hurt you.
- Everything new is light on the computer: carrying you inside costs 0.004 ms a tick on average (wanted under 0.3 ms), drawing the whole tank 0.03 ms a frame, the tank's own thinking about 0.1 ms (all from the last full test).
- The look: 26 test pictures are in `war/screens/phase8c-*.png`, and I looked at each one:
  - 8 pictures turned all round from the middle of the deck, plus 2 looking up: daylight, forest, a lake and hillside through clear glass on every side, the sky through the roof, and the underside of the turret and the rocket pod overhead.
  - `mg_gunner`: a camouflaged machine gunner seen from behind at his gun, aiming out through the glass, with burning wrecks outside, the ammunition rack and the map table beside him.
  - `gunner`: the gunner on the turret platform behind a yellow rail, both hands on the hand wheels. He leans back a little.
  - `commander`: the commander with binoculars on his raised seat beside the turret column, the turret ring overhead, sky through the glass.
  - `loader`: the loader at the shell stand beside the turret, with shells at his feet; behind him the driver at his dashboard and the map table.
  - `medic`: the medic (red crosses on helmet and arm) by the green bed, with a radar screen on the desk beside him.
  - `front_glass`: the medic by the bed and drip stand, the driver at the dashboard with 3 screens, the radio desk, and clear glass ahead.
  - `driver`: close on the driver in his seat at the dashboard.
  - `inside_driving`: taken while the tank drove: the co-driver, the map table, the radio and a machine gunner.
  - `deck`: the whole deck from the back.
  - `bay`: the bay below, with its rails, the raised ramp, and the machine gunners on the side galleries above.
  - Outside: `out_side` shows the whole tank in camouflage with "217", a flag, the glass all round and the crew visible inside; `out_rear_ramp` shows the ramp down and a small tank rolling out; `out_glass_gunner` and `out_glass_deck` show the crew through the glass from outside; `out_rear_high` and `out_front34` are wide views.
- How to use it:
  - Walk up the lowered back ramp, or right-click the hull to go in by the side hatch.
  - Right-click a seat inside to sit in it; Shift to stand up again.
  - Press B while walking inside: the driver drives to where you look. B again: he stops.
  - Walk off the end of the lowered ramp to get out. The ramp comes down when the tank stops and someone stands at the back of the bay.
  - Shift + right-click the tank with nobody aboard to pack it up: it now goes into your inventory (dropped on the ground only if your inventory is full).

## What Ethan should do
- Open Minecraft with Spotlight "java" as usual. The new mod went into it at 03:18 on 14 Oct while it was closed (checked byte for byte).
- Your "Java Play" copy still has the old mod until the manager refreshes it.
- To try it: place a big tank with its spawn egg (it comes with its crew), walk up the ramp or right-click the hull, walk around, and press B to make it drive.

## What is not working or not proven
- Nobody has played it with real hands yet: everything above was done by the test robot.
- The game only allows square hit boxes, so the tank's box is 12 by 8 and the long body sticks out of it front and back. Bullets and clicks use the real body, but blocks and other mobs bump into the square box.
- The gunner on the turret platform leans back a little in the pictures, and the commander's head is close to the gunner's.
- The front furniture (dashboard, radio desk) stands just inside the front glass, so from inside you look over it, not through it.
- In the first full test 9 checks failed. Fixed in the game: the robot walking out was pulled back in at the end of the ramp, and a called-back small tank circled instead of turning round. Fixed in the test: picture timing, the timing of two old checks, and packing up (it now goes into the inventory).
- In the second full test 3 checks failed. Two were fixed in the test, not the game: the fire check read too early while the computer was busy, and the helicopter see-through pictures caught something moving behind the helicopter (the world is now frozen and the clouds off for those pictures). The third was the old green power-blast beam (flaky before, not touched). All 3 passed in the third full test.
- In the third full test one old jet check failed: the bomb came back after exactly 75 seconds as it should, but the jet's speed strip still said "BOMB 1s" a quarter of a second later. It passed in the first and second full tests. I did not change it.
- Old flaky checks from earlier phases (not touched): the howitzer wall check, the green power-blast beam, and the pistol's firing rate count.
- Old tests changed: packing up the big tank now expects it in the inventory; the helicopter gunner spacing check now waits until the gunners have sat down (it read them before they had in a busy test).
