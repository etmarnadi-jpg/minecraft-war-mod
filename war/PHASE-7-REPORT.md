# War phase 7: helicopters (13 Oct 2026)

## The result
- The army has helicopters now. The last full test passed every check: 156 passed, 0 failed (all 11 helicopter checks included). The new mod is already in your game.
- The helicopter is a real smooth 3D model, about 13 blocks long with a 14-block rotor:
  - a rounded olive camo body with a glass nose bubble, a tail boom with a swept fin, a spinning tail rotor and a small wing at the back;
  - skids, two stub wings with a gun pod each, an engine hump with two exhausts and an antenna;
  - both side doors open, with a six-barrel door gun on a post at each of the 4 doors;
  - a 4-blade main rotor that turns into a see-through blur disc at speed;
  - white tail numbers, "WM-712" on the tail boom and a round badge on each door.
- The Captain's helicopter is black with gold lines, a white stripe with "CAPTAIN" on it, a taller antenna and a centre gun on the back ramp that only you can use.
- Flying it yourself (proven in the test game):
  - Space takes it up (30 blocks in about 5 seconds). With no key held it holds its height exactly.
  - W flies forward. It tips its nose down as it speeds up and banks into turns and sideways moves. The mouse turns it smoothly.
  - Left Ctrl brings it down, and it lands softly.
  - Shift does nothing high up, so you cannot fall out by mistake. On the ground, or within 4 blocks of it, Shift lets you out.
  - Shift+Space 20 or more blocks up: you jump out with a parachute.
  - The screen shows speed, height, climb, health, and whether you can get out.
- Door guns:
  - Soldiers at the doors shoot at the city's people and golems on their own side of the helicopter, with flash and empty cases.
  - In a gun seat you fire with the right mouse button, reload with V, and see the gun's ammo on the screen.
- It is tough: 220 health (the Captain's 350), and bullets do half damage. The crew cannot be hurt until it is down to a quarter of its health. At 0 it spins down, blows a crater where it hits, and throws the crew out with slow falling so they live.
- Paratroopers: 20 jumped from 5 helicopters 70 blocks up. All 20 parachutes opened (green and white canopies), all 20 landed alive and unhurt, and all 20 marched off after landing. The slowest took 14 seconds from the door to the ground.
- The Captain: called from 300 blocks away, it was over you in 16 seconds, landed beside you, and you were in your seat at 25 seconds. Told to follow, it circled you 30 up. Told to attack the city, it circled the target and its door guns fired 136 times. Calling again while it is alive brings the same one; after it is shot down you must wait 2 minutes.
- It is light for the computer: 10 helicopters flying in a circle at once kept the game at a full 20 ticks a second. The closest any two came was 12.5 blocks in the last full test. From far away only the rotor discs are drawn.
- Pilots: no gun, a white rounded flight helmet with a visor and oxygen mask. The Captain's pilot has a gold band and a gold stripe on his helmet. The door gunners wear the camo combat helmet with a headset and keep both hands on the gun.
- The flight helmet is now a smooth rounded helmet instead of a white cube, on the soldiers and on you when you wear the jet pilot helmet.
- The look: 21 test pictures are in `war/screens/phase7-heli_*.png` and each was looked at: side, front, top, rear, three-quarter, cockpit, the door gunners and one close up, from below while hovering, the Captain from both sides and its ramp gun, the crew from the front and back, the door guns firing, the fleet near and far, the paratroopers coming down, one canopy close up, the crash spin and the Captain arriving.

## What Ethan should do
- Nothing to install: the new mod is already in your game (put in at 11:54 on 13 Oct while the game was closed, checked byte for byte). Open Minecraft as usual.
- To try it:
  - The helicopter is in the creative tab and in the starter kit. Place it, right-click to get in.
  - `/warspawn gunship` puts a crewed helicopter in the air in front of you.
  - `/warcaptain` calls your Captain; `/warcaptain follow`, `/warcaptain attack`, `/warcaptain return` give it orders.
- The war buttons, the radio, the base and the city come in later phases.

## What is not working or not proven
- Nobody has flown it with real hands yet: everything above was done by the test robot. Try it once and say what feels wrong.
- Two older checks (the F hit while holding Shift, and the bomb timer on the jet screen) each failed once in six full tests and passed in the other five. The jet gun check failed once because of a timing mistake in the test itself, which is now fixed (it passed in the last run). None of these are in the helicopter.
- The jet pilot helmet you can wear changed too: it is now the same smooth rounded helmet as the helicopter pilots wear, not a white cube.
- No roundel or writing on the helicopter's nose (the badges are on the doors and the numbers on the tail).
- The war buttons, the radio orders and the base helipad are not built yet (later phases); for now the Captain is called with `/warcaptain`.
