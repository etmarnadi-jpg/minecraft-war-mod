# War phase 3: the fighter jet (12 Oct 2026)

## The result
- The fighter jet is finished and is in Ethan's game now (put in at 21:52 on 12 Oct, while his game was closed).
- Proven in the test game:
  - It takes off, turns smoothly with a real bank, stalls gently and lands softly.
  - It gets hurt in a crash.
  - It shows speed, height, throttle, gun heat, missiles and the bomb countdown on screen.
  - Ejecting works: you float down unhurt, and the empty jet dives and crashes.
- Twin cannons: proven. 60 rounds, then they overheat, cool for 2 seconds and fire again.
- Missiles on F: proven.
  - A missile locks on a target 100 blocks away, curves to it and hits it.
  - Holding F fires all 4, one every 2 seconds.
  - The rails then stay empty for 15 seconds, and all 4 come back.
- The bomb on Space: proven.
  - It falls ahead of the jet at the jet's speed and lands exactly where it should.
  - It blasts a big crater plus three smaller blasts, and the jet and pilot are not hurt.
  - Space again before 75 seconds does nothing, and the screen counts down. The 75 seconds were measured exactly.
- Pilot gear (white helmet, gold visor, oxygen mask with hose to the chest, cheek fittings, flight suit, trousers, boots):
  - It is in the kit and worth 8 armour.
  - It shows on the player, on a stand-in pilot and on the pilot sitting in the jet.
  - The front close-up clearly shows the mask, visor and hose.
- The tank climbing out of its own crater (from phase 2) is fixed, and passed in the last 3 runs.

## What Ethan should do
Open Minecraft and fly the jet: it is in your kit (`/warkit`). F fires missiles, Space drops the bomb, Shift ejects.

## What is not working or not proven
- In the final test run, 4 checks of 96 failed, all on timing while the Mac was busy:
  - The jet dive check started before the test had moved the pilot into the new jet. The test is fixed, but that fix has not been run yet.
  - Three old checks (the AK's speed, the machine gun's speed, and the Mask of Doom beam picture) were slow or missed a frame. The same code passed in the 3 runs before.
- From the side, the mask and hose are only partly visible; from the front they are clear.
- Computer-flown pilots wearing the gear come with the soldiers in phase 5.
