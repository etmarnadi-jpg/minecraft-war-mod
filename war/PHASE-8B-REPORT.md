# War phase 8B: the jet pilot's view, open helicopters, roomier vehicles (13 Oct 2026)

## The result
- Phase 8B is built, tested and in your game (the last full test: 201 checks passed, 0 failed).
- The jet:
  - From the pilot's seat you now see out clearly: no glass, no tint and no nose in the way. Before, the jet covered up to the whole middle of the screen; now it covers none of it in all 8 test views.
  - Press C in the jet to switch between three views: the pilot's seat, a chase view from behind, and a wide chase view further back.
  - In the pilot's seat your hand is not drawn, and a strip at the bottom shows speed, height, health and weapons.
  - The canopy is 12% wider and taller (you see it in the chase views).
- The helicopter is open, as you asked:
  - Both sides of the cabin are open from the cockpit to the tail, with no walls, doors, windows or posts between the guns. You can see straight through it: yes. In the side pictures you see the sky and the ground through the cabin; only the bench frame and the gun posts are in the way.
  - The cabin is about 40% longer, 25% wider and 20% taller. A troop bench runs down the middle, with a tube-frame back you can see through. The Captain's helicopter got the same.
  - The 4 door guns are 3.1 blocks apart on each side and 3.5 across. Each one turns 120 degrees each way (was 80) and points 80 degrees down (was 70).
  - In the test all 4 gunners fired on both sides and hit zombies on both sides and below.
  - All 10 helicopters still fit on their pads.
- Every vehicle is roomier and less fussy:
  - The Humvees and the truck are 20% bigger, with benches and seats further apart.
  - Right-click the seat you want and you get it; you do not have to drive first.
  - Press B to move to the next free seat.
  - Shift gets you out on the side you look to, onto solid ground. You are never put inside blocks and take no fall damage.
  - From the gun seats you can look and aim all the way round.
  - The car and the small tank now have proper seats. The tank has a second seat for the commander on the back deck, with his own gun that shoots all round.
  - The crosshair now finds a vehicle at any seat, along its whole length, not only in the middle.
  - No "you cannot do that" messages were found for harmless things.
- Faster, and they climb more:
  - The car, both Humvees and the truck: 20% faster, turn 25% faster, climb 4 blocks (was 3).
  - The tank: 15% faster, climbs 9 blocks (was 7).
  - The helicopter: 15% faster forward, climbs 20% faster, turns 20% faster.
  - The soldiers who drive them get the same numbers. The jet flies as before. All old and new numbers are in `war/PROGRESS.md`.
  - On the test obstacle course (a fence, a 1-block step and a ramp) every ground vehicle got through. The worst it got stuck was 0.1 seconds.
- Everything new is light on the computer: each new part costs well under 1 millisecond on average (jet camera 0.005 ms, jet speed strip 0.03 ms, drawing the helicopter 0.03 ms, the crosshair helper 0.002 ms).
- The look: 27 test pictures are in `war/screens/phase8b-*.png` and each was looked at:
  - The helicopter from the left, the right and the front: the cabin is open and you see the troops on the bench and the sky behind them.
  - From close beside it (`heli_through_right_close`): you see straight through the cabin to the ground and sky on the other side.
  - From above, the 10 helicopters on their 10 pads, and the black-and-gold Captain with its open sides.
  - From inside on the bench: out of the left side past a door gunner, and across the cabin past the other two gunners to the Captain outside.
  - The Humvees, the truck and the tank with every seat filled, and the Humvee crossing the obstacle course.
  - The jet from the pilot's seat (level, banking, diving, looking left, right and down, on the runway, a target ahead), the chase view, the wide view and the speed strip.

## What Ethan should do
- Open Minecraft with Spotlight "java" as usual. The new mod went into it at 23:06 on 13 Oct while it was closed (checked byte for byte).
- Your "Java Play" copy still has the old mod until the manager refreshes it.
- To try it: get in a helicopter, Humvee or truck and right-click the seat you want, press B to change seats, and press C in the jet.

## What is not working or not proven
- One old check is flaky: the howitzer wall check (from phase 8). It passed in all 3 full tests, but failed in two short tests with 163 and 166 of the 216 wall blocks standing (it wants 173). I did not change it.
- In the second full test, two old checks failed once and passed in the first and third: the green power-blast beam (drawn in 0 pieces once; it has done this before) and the pistol's firing rate (the test read its count one shot behind). I did not touch either.
- Nobody has played it with real hands yet: everything above was done by the test robot.
- The helicopter's clickable shape for the crosshair (5.6 blocks to the nose, 3.6 to the back) is my estimate from the drawing. It worked for all 33 seat clicks in the test.
- The game's own F3 plus B (show hit boxes) may also change your seat while you sit in a vehicle. Not checked.
- Old tests changed (as the spec asked): the climb checks now expect the new numbers. The tank must climb 9 and is refused at 10 (was refused at 9). The car must climb 4 and is refused at 5 (was refused at 4). Every other old check is unchanged.
