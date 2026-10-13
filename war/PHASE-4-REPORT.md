# War phase 4: the big tank (13 Oct 2026)

## The result
- The big tank ("daddy tank") is finished. It goes into your game the next time you close Minecraft; it was ready at 02:46 on 13 Oct.
- It is the biggest machine in the mod: 6 blocks wide, 4.6 high and 12 long.
- Every big tank check passed in all 3 final test runs. Proven in the test game:
  - Right-click boards it. You are always the driver, even when soldiers got in first.
  - It drove 30 blocks in 2.5 seconds.
  - It climbs a 9-block wall (on top in under 3 seconds) and stops at a 10-block wall.
  - It has 3000 health.
  - The big gun blew a crater 13 deep and about 30 wide in dirt. The tank and the driver were not hurt.
  - The tank drove down into its own crater and out the other side by itself, in about 6 seconds.
  - The gun fires once every 36 ticks (1.8 seconds).
  - F fires 4 rockets at once, every 60 ticks (3 seconds).
  - It is bullet-proof. 500 rifle bullets at the window did nothing to the tank or the driver, and each one made sparks.
  - Arrows, thrown things and a zombie's punch did not hurt the driver.
  - A small explosion beside it hurt the tank a little and the driver not at all.
  - You plus 4 soldiers stay seated for 30 seconds. A sixth soldier is turned away.
  - Shift + right-click on an empty big tank packs it back into the item.
  - It is in the kit (`/warkit`) and the creative tab. Recipe: 4 tanks, 3 iron blocks, 2 glass.
  - It is light for the computer: well under 1 ms a tick to run and to draw.
- The look (pictures in `war/screens/phase4-*.png`, all checked):
  - Outside: green and brown camouflage, the number 217, flags, side skirts and road wheels. The tracks move. The turret turns by itself. It has a long gun with a muzzle brake, two rocket pods and an aerial.
  - Inside: a seated cabin with bullet-proof windows you can see through. It has lit screens, switches, levers, a grated floor, seats for the soldiers, a shell rack and a radio.
  - From outside you can see the soldiers sitting inside through the windows.

## What Ethan should do
Close Minecraft once so the new version goes in, then open it and type `/warkit`. The big tank is the last item in your kit.
- Right-click it to get in.
- Right-click fires the big gun. F fires the rockets.
- Shift gets you out.
- Shift + right-click packs it back into the item.

## What is not working or not proven
- Out of 116 checks, 2 older checks (a gun's on-screen ammo picture and a jet bomb drop) failed in the last test run. Both were mistakes in the tests, not in the game, and both passed in the 2 runs before. The tests are fixed, but the fixes have not been run yet: only 3 test runs were allowed.
- Each big gun shot makes the game pause for about a hundredth of a second while the crater settles. You are unlikely to notice it.
- You cannot walk around inside the tank while it moves (Minecraft does not allow that). You sit in the cabin and can look all around it.
- Health is stored as 1000 and every hit counts a third, because Minecraft does not allow more than 1024. It behaves as 3000.
